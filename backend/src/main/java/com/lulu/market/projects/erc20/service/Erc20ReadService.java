package com.lulu.market.projects.erc20.service;

import com.lulu.market.projects.erc20.config.Erc20Properties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.web3j.abi.FunctionEncoder;
import org.web3j.abi.FunctionReturnDecoder;
import org.web3j.abi.TypeReference;
import org.web3j.abi.datatypes.Address;
import org.web3j.abi.datatypes.Function;
import org.web3j.abi.datatypes.Type;
import org.web3j.abi.datatypes.Utf8String;
import org.web3j.abi.datatypes.generated.Uint256;
import org.web3j.abi.datatypes.generated.Uint8;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.core.DefaultBlockParameterName;
import org.web3j.protocol.core.methods.request.Transaction;
import org.web3j.protocol.core.methods.response.EthCall;

import java.io.IOException;
import java.math.BigInteger;
import java.util.Collections;
import java.util.List;

/**
 * 通过 web3j 直接读取 LuLuCoin 合约的 view 函数（不写链，无 gas 消耗）。
 *
 * <p><b>两种调合约的方式对比：</b></p>
 * <ul>
 *   <li><b>生成 Wrapper</b>：用 {@code web3j generate solidity} 从 ABI 生成强类型 Java 类，
 *       调用像 {@code coin.balanceOf(addr).send()}。优点：类型安全、IDE 自动补全。
 *       缺点：每改合约要重生成、构建步骤多。</li>
 *   <li><b>手写 ABI 编码</b>（本类做法）：用 {@code Function} + {@code FunctionEncoder}
 *       手动构造调用数据。优点：零代码生成、合约小调整不用重新生成。
 *       缺点：调用代码偏底层、字段拼写错只能运行时发现。</li>
 * </ul>
 *
 * <p><b>调用流程（以 {@code totalSupply()} 为例）：</b></p>
 * <ol>
 *   <li>{@code Function fn} 描述函数：name + 入参 + 出参类型</li>
 *   <li>{@code FunctionEncoder.encode(fn)} 算出 calldata：4 字节函数选择器 + ABI 编码的参数</li>
 *   <li>{@code eth_call} RPC 把 calldata 发给合约，节点本地模拟执行（不上链、不花 gas）</li>
 *   <li>{@code FunctionReturnDecoder.decode(...)} 解析返回值，按预声明的出参类型还原</li>
 * </ol>
 *
 * <p><b>{@code @Bean Web3j} 来自 {@link com.lulu.market.shared.config.Web3Config}。</b>
 * 整个 Spring 容器只有一个 Web3j 实例，多个项目共用 RPC 连接。</p>
 *
 * <p><b>异常处理：</b>这里把 IOException 包成 RuntimeException 抛出。
 * 实际生产应该有重试 + 降级 + 监控。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class Erc20ReadService {

    private final Web3j web3j;
    private final Erc20Properties props;

    /** 合约的 token name（如 "LuLuCoin"） */
    public String name() {
        return callString("name");
    }

    /** 合约的 token symbol（如 "LLC"） */
    public String symbol() {
        return callString("symbol");
    }

    /**
     * 小数位数。ERC20 标准用 uint8 返回，OpenZeppelin 默认 18（与 ETH 一致）。
     * 前端显示时要除以 10^decimals 才是用户视角的金额。
     */
    public Integer decimals() {
        Function fn = new Function("decimals", Collections.emptyList(),
            List.of(new TypeReference<Uint8>() {}));
        BigInteger result = callUint(fn);
        return result.intValue();
    }

    /** 全网总量。mint 增加，burn 减少。 */
    public BigInteger totalSupply() {
        Function fn = new Function("totalSupply", Collections.emptyList(),
            List.of(new TypeReference<Uint256>() {}));
        return callUint(fn);
    }

    /** 某地址当前余额。 */
    public BigInteger balanceOf(String address) {
        Function fn = new Function("balanceOf",
            List.of(new Address(address)),                         // 入参
            List.of(new TypeReference<Uint256>() {}));             // 出参类型
        return callUint(fn);
    }

    /** Ownable 合约的当前 owner 地址。 */
    public String owner() {
        Function fn = new Function("owner", Collections.emptyList(),
            List.of(new TypeReference<Address>() {}));
        String encoded = FunctionEncoder.encode(fn);
        EthCall response = ethCall(encoded);
        List<Type> decoded = FunctionReturnDecoder.decode(response.getValue(), fn.getOutputParameters());
        return decoded.isEmpty() ? null : ((Address) decoded.get(0)).getValue();
    }

    /** 配置里的合约地址，方便 Controller 拼到响应里。 */
    public String contractAddress() {
        return props.getContracts().getLuluCoin();
    }

    // ===== 内部辅助方法 =====

    /** 调用返回字符串的 view 函数（name / symbol）。 */
    private String callString(String fnName) {
        Function fn = new Function(fnName, Collections.emptyList(),
            List.of(new TypeReference<Utf8String>() {}));
        String encoded = FunctionEncoder.encode(fn);
        EthCall response = ethCall(encoded);
        List<Type> decoded = FunctionReturnDecoder.decode(response.getValue(), fn.getOutputParameters());
        return decoded.isEmpty() ? null : ((Utf8String) decoded.get(0)).getValue();
    }

    /** 调用返回 uint 的 view 函数（totalSupply / balanceOf / decimals）。 */
    private BigInteger callUint(Function fn) {
        String encoded = FunctionEncoder.encode(fn);
        EthCall response = ethCall(encoded);
        List<Type> decoded = FunctionReturnDecoder.decode(response.getValue(), fn.getOutputParameters());
        if (decoded.isEmpty()) return BigInteger.ZERO;
        @SuppressWarnings("unchecked")
        Type<BigInteger> v = (Type<BigInteger>) decoded.get(0);
        return v.getValue();
    }

    /**
     * 发起 eth_call RPC。
     *
     * <p>{@code Transaction.createEthCallTransaction(from, to, data)}：</p>
     * <ul>
     *   <li>{@code from = null}：匿名调用，等价于 msg.sender = 0x0。view/pure 函数不关心 sender</li>
     *   <li>{@code to}：合约地址</li>
     *   <li>{@code data}：ABI 编码后的 calldata</li>
     * </ul>
     *
     * <p>{@code DefaultBlockParameterName.LATEST}：基于最新已确认区块的状态读。
     * 也可以传具体区块号做"历史快照"查询。</p>
     */
    private EthCall ethCall(String encodedFunction) {
        try {
            Transaction tx = Transaction.createEthCallTransaction(
                null, props.getContracts().getLuluCoin(), encodedFunction);
            EthCall response = web3j.ethCall(tx, DefaultBlockParameterName.LATEST).send();
            if (response.hasError()) {
                throw new RuntimeException("ethCall failed: " + response.getError().getMessage());
            }
            return response;
        } catch (IOException e) {
            // 网络层异常，包装重抛。生产建议在外层加重试 / 多 RPC 切换
            throw new RuntimeException(e);
        }
    }
}
