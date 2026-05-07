package com.lulu.market.projects.erc20.repository;

import com.lulu.market.projects.erc20.entity.Erc20Event;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Erc20Event 的数据访问层。
 *
 * <p><b>Spring Data JPA 速记（Java 视角）：</b></p>
 * <ul>
 *   <li>继承 {@link JpaRepository} 自动获得 {@code save / findById / findAll / delete / count} 等方法</li>
 *   <li>类型参数 {@code <Erc20Event, Long>}：实体类 + 主键类型</li>
 *   <li>不用写实现类，Spring 在启动时通过 JDK 动态代理生成实现</li>
 * </ul>
 *
 * <p><b>{@code @Query} 用 JPQL（不是原生 SQL）：</b>
 * 引用的是实体名（{@code Erc20Event}）和字段名（{@code e.eventType}），
 * Hibernate 会翻译成对应表名和列名。优点：跨数据库可移植 + 编译期可检查实体属性。</p>
 *
 * <p><b>Postgres + nullable 参数的坑（很重要）：</b>
 * 当一个 nullable 参数同时被 {@code IS NULL} 检查和 {@code LOWER(?)} 比较时，
 * 给 PG 喂 null，JDBC 驱动推断不出参数类型，默认绑成 {@code bytea}，
 * 而 PG 没有 {@code lower(bytea)} 函数，会报：</p>
 * <pre>错误: 函数 lower(bytea) 不存在</pre>
 *
 * <p>修法：用 {@code ""}（空串）当哨兵值替代 null。{@code String} 类型一定能正确绑成 VARCHAR。
 * Controller 传参时也要把 null/blank 转 ""。</p>
 */
public interface Erc20EventRepository extends JpaRepository<Erc20Event, Long> {

    /**
     * 按合约 + 可选事件类型 + 可选地址过滤，分页返回（按区块倒序）。
     *
     * @param contract 必填，合约地址
     * @param type     可空，{@code null} 表示不过滤
     * @param address  必填（不过滤就传 ""），匹配 from 或 to 都算命中
     * @param pageable 分页参数（从 Controller 传 {@code PageRequest.of(page, size)}）
     */
    @Query("""
        SELECT e FROM Erc20Event e
        WHERE LOWER(e.contract) = LOWER(:contract)
          AND (:type IS NULL OR e.eventType = :type)
          AND (:address = '' OR LOWER(e.fromAddress) = LOWER(:address) OR LOWER(e.toAddress) = LOWER(:address))
        ORDER BY e.blockNumber DESC, e.logIndex DESC
        """)
    Page<Erc20Event> search(@Param("contract") String contract,
                             @Param("type") Erc20Event.Type type,
                             @Param("address") String address,
                             Pageable pageable);
}
