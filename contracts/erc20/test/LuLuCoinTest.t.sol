// SPDX-License-Identifier: MIT

pragma solidity ^0.8.20;

// Foundry 的测试基类，类比 JUnit5 的 org.junit.jupiter.api 入口。
// 文件名以 .t.sol 结尾、合约继承 Test、函数名以 test 开头才会被 `forge test` 识别。
import "forge-std/Test.sol";
import {LuLuCoin} from "../src/LuLuCoin.sol";

/// @notice LuLuCoin 的回归测试：覆盖 owner 与非 owner 两条路径的 mint/burn。
contract LuLuCoinTest is Test {
    LuLuCoin public llc;

    // vm.addr(n) 由私钥常量 n 推导地址，固定可重现——类似 JUnit 里写死的测试夹具。
    address owner = vm.addr(1);
    address user = vm.addr(2);

    /// @dev 每个 test 函数前都会跑一遍 setUp，等价于 JUnit 的 @BeforeEach。
    function setUp() public {
        llc = new LuLuCoin(owner);
        vm.deal(owner, 10 ether); // 给 owner 充值 10 ETH 作为 gas，链上交易必须有原生币付费
    }

    /// @notice 正例：owner 调 mint 应成功，余额按预期增加。
    function testSuccessIfOwnerMint() public {
        // startPrank/stopPrank 之间的所有调用都会被伪装成 owner 发出的——
        // 类比 Mockito 的 SecurityContextHolder.setContext(...) 临时切换调用者。
        vm.startPrank(owner);
        llc.mint(10 ether); // 这里的 `ether` 是字面量后缀，等于 10 * 10^18
        vm.stopPrank();

        assertEq(llc.balanceOf(owner), 10 ether); // 类比 JUnit 的 assertEquals
    }

    /// @notice 反例：非 owner 调 mint 必须 revert。
    /// @dev `expectRevert` 必须紧贴下一行外部调用，否则会捕错位置。
    function testRevertIfUserMint() public {
        vm.startPrank(user);
        vm.expectRevert(); // 类比 JUnit 的 assertThrows，不传参数表示「任意 revert 都接受」
        llc.mint(10 ether);
        vm.stopPrank();

        assertEq(llc.balanceOf(user), 0 ether); // 状态没被改动
    }

    /// @notice 正例：owner 先 mint 再 burn，余额按差值变化。
    function testSuccessIfOwnerBurn() public {
        vm.startPrank(owner);
        llc.mint(10 ether);
        vm.stopPrank();

        assertEq(llc.balanceOf(owner), 10 ether);

        vm.startPrank(owner);
        llc.burn(5 ether);
        vm.stopPrank();

        assertEq(llc.balanceOf(owner), 5 ether);
    }

    /// @notice 反例：非 owner 调 burn 必须 revert，且不影响双方余额。
    function testRevertIfUserBurn() public {
        vm.startPrank(owner);
        llc.mint(10 ether);
        vm.stopPrank();

        assertEq(llc.balanceOf(owner), 10 ether);

        vm.startPrank(user);
        vm.expectRevert();
        llc.burn(5 ether);
        vm.stopPrank();

        // revert 已让整笔交易回滚，状态应保持原样
        assertEq(llc.balanceOf(owner), 10 ether);
        assertEq(llc.balanceOf(user), 0 ether);
    }
}
