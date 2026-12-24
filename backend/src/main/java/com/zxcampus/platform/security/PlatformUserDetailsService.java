package com.zxcampus.platform.security;

import com.zxcampus.platform.entity.PlatformAccount;
import com.zxcampus.platform.mapper.PlatformAccountMapper;
import java.util.List;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
public class PlatformUserDetailsService implements UserDetailsService {

    private final PlatformAccountMapper accountMapper;

    public PlatformUserDetailsService(PlatformAccountMapper accountMapper) {
        this.accountMapper = accountMapper;
    }

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        PlatformAccount account = accountMapper.findByUsername(username);
        if (account == null) {
            throw new UsernameNotFoundException("账号不存在");
        }
        List<String> roleCodes = accountMapper.findRoleCodes(account.getId());
        return new PlatformUserPrincipal(
                account.getId(),
                account.getUsername(),
                account.getPasswordHash(),
                account.getDisplayName(),
                account.getStatus(),
                roleCodes,
                null);
    }
}
