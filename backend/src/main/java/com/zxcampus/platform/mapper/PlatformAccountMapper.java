package com.zxcampus.platform.mapper;

import com.zxcampus.platform.entity.PlatformAccount;
import com.zxcampus.platform.entity.PlatformMenu;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface PlatformAccountMapper {

    @Select("""
            SELECT id, username, password_hash, display_name, status, created_at, updated_at
            FROM platform_account
            WHERE username = #{username}
            """)
    PlatformAccount findByUsername(@Param("username") String username);

    @Select("""
            SELECT id, username, password_hash, display_name, status, created_at, updated_at
            FROM platform_account
            WHERE id = #{accountId}
            """)
    PlatformAccount findById(@Param("accountId") Long accountId);

    @Select("""
            SELECT r.code
            FROM platform_role r
            JOIN platform_account_role ar ON ar.role_id = r.id
            WHERE ar.account_id = #{accountId}
            ORDER BY r.id
            """)
    List<String> findRoleCodes(@Param("accountId") Long accountId);

    @Select("""
            SELECT DISTINCT m.id, m.parent_id, m.code, m.name, m.path, m.icon, m.sort_order, m.status
            FROM platform_menu m
            JOIN platform_role_menu rm ON rm.menu_id = m.id
            JOIN platform_account_role ar ON ar.role_id = rm.role_id
            WHERE ar.account_id = #{accountId}
              AND m.status = 'ENABLED'
            ORDER BY m.sort_order, m.id
            """)
    List<PlatformMenu> findEnabledMenusByAccountId(@Param("accountId") Long accountId);

    @Select("""
            SELECT id, username, password_hash, display_name, status, created_at, updated_at
            FROM platform_account
            ORDER BY id
            """)
    List<PlatformAccount> findAllAccounts();

    @Select("""
            SELECT DISTINCT m.id, m.parent_id, m.code, m.name, m.path, m.icon, m.sort_order, m.status
            FROM platform_menu m
            JOIN platform_role_menu rm ON rm.menu_id = m.id
            JOIN platform_role r ON r.id = rm.role_id
            JOIN platform_account_role ar ON ar.role_id = r.id
            WHERE ar.account_id = #{accountId}
              AND r.code = #{roleCode}
              AND m.status = 'ENABLED'
            ORDER BY m.sort_order, m.id
            """)
    List<PlatformMenu> findEnabledMenusByAccountAndRole(
            @Param("accountId") Long accountId, @Param("roleCode") String roleCode);

    @Insert("""
            INSERT INTO platform_account (id, username, password_hash, display_name, status)
            VALUES (#{id}, #{username}, #{passwordHash}, #{displayName}, #{status})
            """)
    int insertAccount(PlatformAccount account);

    @Insert("""
            INSERT IGNORE INTO platform_account_role (account_id, role_id)
            SELECT #{accountId}, id FROM platform_role WHERE code = #{roleCode}
            """)
    int insertAccountRole(@Param("accountId") Long accountId, @Param("roleCode") String roleCode);
}
