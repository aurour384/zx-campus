package com.zxcampus.platform.mapper;

import com.zxcampus.platform.entity.PlatformAccount;
import com.zxcampus.platform.entity.PlatformMenu;
import java.util.List;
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
}
