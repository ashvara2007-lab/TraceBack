package com.traceback.traceback.security;

import com.traceback.traceback.model.User;
import com.traceback.traceback.repository.UserRepository;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

@Service
public class CustomUserDetailsService implements UserDetailsService {

    private final UserRepository userRepository;

    public CustomUserDetailsService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    public UserDetails loadUserByUsername(String identifier)
            throws UsernameNotFoundException {

        String trimmed = identifier == null ? "" : identifier.trim();

        User user = trimmed.contains("@")
                ? userRepository.findByEmail(trimmed.toLowerCase()).orElse(null)
                : userRepository.findByPhoneNumber(trimmed)
                        .or(() -> userRepository.findByEmail(trimmed.toLowerCase()))
                        .orElse(null);

        if (user == null) {
            throw new UsernameNotFoundException("User not found");
        }

        String encodedPassword = (user.getPassword() == null || user.getPassword().isBlank())
                ? "{noop}" + UUID.randomUUID()
                : user.getPassword();

        return new TraceBackUserDetails(
                user.getEmail(),
                encodedPassword,
                List.of(new SimpleGrantedAuthority("USER")),
                user.getTokenVersion()
        );
    }

    public static final class TraceBackUserDetails extends org.springframework.security.core.userdetails.User {
        private final long tokenVersion;

        public TraceBackUserDetails(
                String username,
                String password,
                Collection<? extends GrantedAuthority> authorities,
                long tokenVersion
        ) {
            super(username, password, authorities);
            this.tokenVersion = tokenVersion;
        }

        public long getTokenVersion() {
            return tokenVersion;
        }
    }
}
