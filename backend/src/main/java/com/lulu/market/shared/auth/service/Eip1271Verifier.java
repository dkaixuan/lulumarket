package com.lulu.market.shared.auth.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.web3j.abi.FunctionEncoder;
import org.web3j.abi.FunctionReturnDecoder;
import org.web3j.abi.TypeReference;
import org.web3j.abi.datatypes.Function;
import org.web3j.abi.datatypes.Type;
import org.web3j.abi.datatypes.DynamicBytes;
import org.web3j.abi.datatypes.generated.Bytes32;
import org.web3j.abi.datatypes.generated.Bytes4;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.core.DefaultBlockParameterName;
import org.web3j.protocol.core.methods.request.Transaction;
import org.web3j.protocol.core.methods.response.EthCall;
import org.web3j.utils.Numeric;

import java.util.Arrays;
import java.util.List;

/**
 * EIP-1271 合约钱包签名验证。
 *
 * <p><b>背景：合约钱包 vs EOA</b></p>
 * <ul>
 *   <li><b>EOA（普通钱包）</b>：地址背后是私钥。签名 = ECDSA(privateKey, msgHash)。
 *       可以从 (msgHash, signature) 反推出地址（{@code ecrecover}），无需链上交互</li>
 *   <li><b>合约钱包</b>（Argent / Safe / 4337 账户抽象等）：地址背后是合约，没有传统私钥。
 *       签名规则由合约自定义（多签 / 时间锁 / 社交恢复都可能）。
 *       验证必须问合约本身</li>
 * </ul>
 *
 * <p><b>EIP-1271 标准化了"问合约"的接口：</b></p>
 * <pre>
 *  function isValidSignature(bytes32 hash, bytes signature) external view returns (bytes4);
 * </pre>
 *
 * <ul>
 *   <li>合约自己判断 {@code signature} 是否对 {@code hash} 有效</li>
 *   <li>如果有效，返回 magic value {@code 0x1626ba7e} = {@code bytes4(keccak256("isValidSignature(bytes32,bytes)"))}</li>
 *   <li>如果无效，返回任何其他值 / revert</li>
 * </ul>
 *
 * <p><b>本类调用流程：</b></p>
 * <ol>
 *   <li>把 hash 和 sig 编码成 calldata</li>
 *   <li>用 eth_call 调合约（不上链 / 不花 gas）</li>
 *   <li>解码返回值，比对 magic</li>
 * </ol>
 *
 * <p><b>实战提醒：</b></p>
 * <ul>
 *   <li>EOA 地址调这个会失败（链上 code 是空，eth_call 直接 revert），所以
 *       {@link SiweAuthService} 是先 ecrecover 再回退到 1271</li>
 *   <li>所有异常一律返回 false（非法签名/非合约/RPC 异常一视同仁），不暴露内部错误</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class Eip1271Verifier {

    /** EIP-1271 magic value：合约返回这个 4 字节才算签名通过。 */
    private static final byte[] MAGIC = Numeric.hexStringToByteArray("0x1626ba7e");

    private final Web3j web3j;

    /**
     * @param contractAddress 合约钱包地址（也就是登录的 "钱包地址"）
     * @param hash            被签的消息哈希（personal_sign 格式，调用方算好）
     * @param signatureHex    签名值（前端钱包给的，0x 开头 hex）
     * @return true 表示合约确认这个签名有效；false 表示无效 / 出错 / 该地址不是合约
     */
    public boolean isValidSignature(String contractAddress, byte[] hash, String signatureHex) {
        try {
            byte[] sig = Numeric.hexStringToByteArray(signatureHex);

            // 构造 isValidSignature(bytes32 hash, bytes signature) 的调用
            // bytes32 是定长，bytes 是变长（DynamicBytes）
            Function fn = new Function(
                "isValidSignature",
                List.of(new Bytes32(hash), new DynamicBytes(sig)),
                List.<TypeReference<?>>of(new TypeReference<Bytes4>() {})
            );
            String encoded = FunctionEncoder.encode(fn);

            // eth_call: 模拟执行，不花 gas
            EthCall call = web3j.ethCall(
                Transaction.createEthCallTransaction(null, contractAddress, encoded),
                DefaultBlockParameterName.LATEST
            ).send();

            if (call.hasError()) {
                // 合约不存在 / revert / 其他 RPC 错误，都视为验证失败
                log.debug("EIP-1271 call error on {}: {}", contractAddress, call.getError().getMessage());
                return false;
            }

            String result = call.getValue();
            // "0x" 表示返回空（合约无 code 或者 view 函数返回空）
            if (result == null || result.equals("0x")) return false;

            List<Type> decoded = FunctionReturnDecoder.decode(result, fn.getOutputParameters());
            if (decoded.isEmpty()) return false;

            byte[] returned = ((Bytes4) decoded.get(0)).getValue();
            // 必须严格等于 magic value 才算通过
            return Arrays.equals(returned, MAGIC);
        } catch (Exception e) {
            // 任何异常都当成验证失败，不向外抛
            log.debug("EIP-1271 verify failed on {}: {}", contractAddress, e.getMessage());
            return false;
        }
    }
}
