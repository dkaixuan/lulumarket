package com.lulu.market.projects.merkle_airdrop.service;

import com.lulu.market.projects.merkle_airdrop.config.MerkleAirdropProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.web3j.abi.FunctionEncoder;
import org.web3j.abi.FunctionReturnDecoder;
import org.web3j.abi.TypeReference;
import org.web3j.abi.datatypes.Address;
import org.web3j.abi.datatypes.Bool;
import org.web3j.abi.datatypes.Function;
import org.web3j.abi.datatypes.Type;
import org.web3j.abi.datatypes.generated.Bytes32;
import org.web3j.abi.datatypes.generated.Uint256;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.core.DefaultBlockParameterName;
import org.web3j.protocol.core.methods.request.Transaction;
import org.web3j.protocol.core.methods.response.EthCall;
import org.web3j.utils.Numeric;

import java.io.IOException;
import java.math.BigInteger;
import java.util.Collections;
import java.util.List;

/**
 * 读 LLCAirDrop / LuLuCoin 合约的 view 函数。
 *
 * <p>提供：</p>
 * <ul>
 *   <li>{@link #getMerkleRoot()} —— 链上 root，用来和后端本地计算的 root 对比验证</li>
 *   <li>{@link #hasClaimed(String)} —— 用户是否已经领过</li>
 *   <li>{@link #poolBalance()} —— 空投池剩余可发额度（{@code lulucoin.balanceOf(airdrop)}）</li>
 *   <li>{@link #tokenSymbol()} / {@link #tokenDecimals()} —— 代币元信息</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MerkleAirdropReadService {

    private final Web3j web3j;
    private final MerkleAirdropProperties props;

    public String getMerkleRoot() {
        Function fn = new Function("getMerkleRoot", Collections.emptyList(),
            List.of(new TypeReference<Bytes32>() {}));
        EthCall response = ethCall(props.getContracts().getAirdrop(), FunctionEncoder.encode(fn));
        List<Type> decoded = FunctionReturnDecoder.decode(response.getValue(), fn.getOutputParameters());
        if (decoded.isEmpty()) return null;
        byte[] bytes = ((Bytes32) decoded.get(0)).getValue();
        return Numeric.toHexString(bytes);
    }

    public boolean hasClaimed(String address) {
        Function fn = new Function("hasClaimed",
            List.of(new Address(address)),
            List.of(new TypeReference<Bool>() {}));
        EthCall response = ethCall(props.getContracts().getAirdrop(), FunctionEncoder.encode(fn));
        List<Type> decoded = FunctionReturnDecoder.decode(response.getValue(), fn.getOutputParameters());
        if (decoded.isEmpty()) return false;
        return ((Bool) decoded.get(0)).getValue();
    }

    /** 空投合约里还剩多少 LLC（{@code lulucoin.balanceOf(airdrop)}）。 */
    public BigInteger poolBalance() {
        Function fn = new Function("balanceOf",
            List.of(new Address(props.getContracts().getAirdrop())),
            List.of(new TypeReference<Uint256>() {}));
        EthCall response = ethCall(props.getContracts().getLuluCoin(), FunctionEncoder.encode(fn));
        List<Type> decoded = FunctionReturnDecoder.decode(response.getValue(), fn.getOutputParameters());
        if (decoded.isEmpty()) return BigInteger.ZERO;
        @SuppressWarnings("unchecked")
        Type<BigInteger> t = (Type<BigInteger>) decoded.get(0);
        return t.getValue();
    }

    public String airdropAddress() {
        return props.getContracts().getAirdrop();
    }

    public String tokenAddress() {
        return props.getContracts().getLuluCoin();
    }

    private EthCall ethCall(String contractAddress, String encodedFn) {
        try {
            Transaction tx = Transaction.createEthCallTransaction(null, contractAddress, encodedFn);
            EthCall response = web3j.ethCall(tx, DefaultBlockParameterName.LATEST).send();
            if (response.hasError()) {
                throw new RuntimeException("ethCall failed: " + response.getError().getMessage());
            }
            return response;
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }
}
