// SPDX-License-Identifier: MIT

// 锁定编译器版本：^0.8.20 表示 >=0.8.20 且 <0.9.0，类比 Maven 的 [0.8.20,0.9.0)。
// 0.8 之后整数运算自带溢出检查，不再需要 SafeMath。
pragma solidity ^0.8.20;

// Solidity 没有包名，import 走相对/重映射路径；@openzeppelin 在 foundry.toml 里映射到 lib/。
// ERC20、Ownable 是 OpenZeppelin 的标准基类，相当于 Spring 提供的 abstract class。
import {ERC20} from "@openzeppelin/contracts/token/ERC20/ERC20.sol";
import {Ownable} from "@openzeppelin/contracts/access/Ownable.sol";

/// @title LuLuCoin
/// @notice 仅 owner 可铸造/销毁的 ERC-20 代币（Java 视角：相当于一个被 @PreAuthorize 锁住写方法的 JPA 实体）。
/// @dev 多继承顺序：ERC20 提供状态与转账，Ownable 提供权限；Solidity 的 C3 线性化和 Java 的 super 调用类似。
contract LuLuCoin is ERC20, Ownable {
    /// @notice 铸币事件。Java 类比：相当于 Spring 的 ApplicationEvent，链上 + 链下都能订阅。
    /// @param amount 铸造数量（最小单位，类似把 BigDecimal 乘以 10^18 后的 long）。
    /// @dev `indexed` 让该字段进入日志的 topic，前端/索引器可按它过滤——类比给数据库列加索引。
    event Mint(uint256 indexed amount);

    /// @notice 销毁事件，参数语义同 {Mint}。
    /// @param amount 销毁数量（最小单位）。
    event Burn(uint256 indexed amount);

    /// @notice 代币名称。`public` 自动生成同名 getter，相当于 Lombok 的 @Getter。
    string public _name = "LuLuCoin";

    /// @notice 代币符号（一般 3-5 个大写字母）。
    string public _symbol = "LLC";

    /// @param initialOwner 部署后立刻成为 owner 的地址（通常是部署者本人）。
    /// @dev 构造器只在部署时执行一次，类比 Spring Bean 的 @PostConstruct；这里没有初始铸币。
    ///      `ERC20(...)` 和 `Ownable(...)` 是显式调用父类构造器，等价于 Java 的 super(...)。
    constructor(address initialOwner) ERC20(_name, _symbol) Ownable(initialOwner) {}

    /// @notice 由 owner 给自己铸币。
    /// @param _amount 铸造数量（最小单位）。
    /// @dev `onlyOwner` 是 Ownable 提供的 modifier，等价于 Spring 的 @PreAuthorize("hasRole('OWNER')")，
    ///      校验失败会 revert（整笔交易回滚 + gas 部分退还），类比抛 AccessDeniedException。
    ///      `_mint` 是 ERC20 内部方法，前缀下划线表示约定的 internal/protected 可见性。
    function mint(uint256 _amount) public onlyOwner {
        _mint(msg.sender, _amount); // msg.sender 是当前调用者地址，类似 SecurityContextHolder.getAuthentication()
        emit Mint(_amount);          // 写入交易日志，链下监听器可消费——类似发 Kafka 事件
    }

    /// @notice 由 owner 销毁自己持有的代币。
    /// @param _amount 销毁数量；超过余额会被 ERC20 内部 revert。
    /// @dev 失败条件：非 owner 调用、或余额不足。前者由 modifier 拦，后者由 _burn 内部断言。
    function burn(uint256 _amount) public onlyOwner {
        _burn(msg.sender, _amount);
        emit Burn(_amount);
    }
}
