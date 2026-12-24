package com.zxcampus.platform.mapper;

import com.zxcampus.platform.entity.PlatformMenu;
import java.util.List;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface PlatformRbacMapper {

    @Select("SELECT id FROM platform_role WHERE code = #{code}")
    Long findRoleIdByCode(@Param("code") String code);

    @Select("SELECT id FROM platform_role ORDER BY id")
    List<Long> findAllRoleIds();

    @Select("SELECT id FROM platform_menu ORDER BY id")
    List<Long> findAllMenuIds();

    @Select("""
            SELECT id, parent_id, code, name, path, icon, sort_order, status
            FROM platform_menu
            ORDER BY sort_order, id
            """)
    List<PlatformMenu> findAllMenus();

    @Select("SELECT menu_id FROM platform_role_menu WHERE role_id = #{roleId} ORDER BY menu_id")
    List<Long> findMenuIdsByRoleId(@Param("roleId") Long roleId);

    @Delete("DELETE FROM platform_role_menu WHERE role_id = #{roleId}")
    void deleteRoleMenus(@Param("roleId") Long roleId);

    @Insert("INSERT INTO platform_role_menu (role_id, menu_id) VALUES (#{roleId}, #{menuId})")
    void insertRoleMenu(@Param("roleId") Long roleId, @Param("menuId") Long menuId);

    @Delete("DELETE FROM platform_account_role WHERE account_id = #{accountId}")
    void deleteAccountRoles(@Param("accountId") Long accountId);

    @Select("""
            SELECT COUNT(*)
            FROM platform_account_role ar
            JOIN platform_account a ON a.id = ar.account_id
            JOIN platform_role r ON r.id = ar.role_id
            WHERE r.code = 'ADMIN'
              AND a.status = 'ACTIVE'
              AND a.id <> #{excludeAccountId}
            """)
    int countOtherActiveAdmins(@Param("excludeAccountId") Long excludeAccountId);
}
