package com.traceback.traceback.service;

import com.traceback.traceback.dto.AuthResponse;
import com.traceback.traceback.dto.LoginRequest;
import com.traceback.traceback.dto.RegisterRequest;
import com.traceback.traceback.exception.DuplicateEmailException;
import com.traceback.traceback.exception.ResourceConflictException;
import com.traceback.traceback.model.User;
import com.traceback.traceback.repository.UserRepository;
import com.traceback.traceback.security.JwtService;
import com.traceback.traceback.security.LoginRateLimiter;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuthenticationManager authenticationManager;
    private final GoogleAuthService googleAuthService;
    private final LoginRateLimiter loginRateLimiter;

    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            AuthenticationManager authenticationManager,
            GoogleAuthService googleAuthService
    ) {
        this(userRepository, passwordEncoder, jwtService, authenticationManager, googleAuthService, new LoginRateLimiter());
    }

    @Autowired
    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            AuthenticationManager authenticationManager,
            GoogleAuthService googleAuthService,
            ObjectProvider<LoginRateLimiter> loginRateLimiterProvider
    ) {
        this(
                userRepository,
                passwordEncoder,
                jwtService,
                authenticationManager,
                googleAuthService,
                loginRateLimiterProvider != null
                        ? loginRateLimiterProvider.getIfAvailable(LoginRateLimiter::new)
                        : new LoginRateLimiter()
        );
    }

    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            AuthenticationManager authenticationManager,
            GoogleAuthService googleAuthService,
            LoginRateLimiter loginRateLimiter
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.authenticationManager = authenticationManager;
        this.googleAuthService = googleAuthService;
        this.loginRateLimiter = loginRateLimiter != null ? loginRateLimiter : new LoginRateLimiter();
    }

    public AuthResponse register(RegisterRequest request) {

        String email = request.getEmail().trim().toLowerCase();

        if (userRepository.existsByEmail(email)) {
            throw new DuplicateEmailException(
                    "Email is already registered"
            );
        }

        String phoneNumber = request.getPhoneNumber() == null
                || request.getPhoneNumber().isBlank()
                ? null
                : request.getPhoneNumber().trim();

        if (phoneNumber != null && userRepository.existsByPhoneNumber(phoneNumber)) {
            throw new ResourceConflictException(
                    "Mobile number is already registered"
            );
        }

        LocalDateTime now = LocalDateTime.now();

        User user = new User(
                request.getName().trim(),
                email,
                passwordEncoder.encode(request.getPassword())
        );
        user.setPhoneNumber(phoneNumber);
        user.setAuthProvider("LOCAL");
        user.setCreatedAt(now);
        user.setUpdatedAt(now);

        User savedUser;
        try {
            savedUser = userRepository.save(user);
        } catch (DuplicateKeyException ex) {
            if (userRepository.existsByEmail(email)) {
                throw new DuplicateEmailException("Email is already registered");
            }
            throw new ResourceConflictException("Mobile number is already registered");
        }

        return toAuthResponse(savedUser);
    }

    public AuthResponse login(LoginRequest request) {
        return login(request, "unknown");
    }

    public AuthResponse login(LoginRequest request, String clientIp) {

        String identifier = request.resolveIdentifier();
        loginRateLimiter.checkAllowed(clientIp, identifier);

        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(
                            identifier,
                            request.getPassword()
                    )
            );
        } catch (AuthenticationException ex) {
            loginRateLimiter.recordFailure(clientIp, identifier);
            throw ex;
        }

        loginRateLimiter.resetFailures(clientIp, identifier);

        String resolvedEmail = authentication.getName();

        User user = userRepository.findByEmail(resolvedEmail)
                .orElseThrow();

        return toAuthResponse(user);
    }

    public AuthResponse loginWithGoogle(String idToken) {
        return loginWithGoogle(idToken, "unknown");
    }

    public AuthResponse loginWithGoogle(String idToken, String clientIp) {
        loginRateLimiter.checkIpAllowed(clientIp);
        GoogleAuthService.GoogleUserInfo googleUser;
        try {
            googleUser = googleAuthService.verifyIdToken(idToken);
        } catch (AuthenticationException ex) {
            loginRateLimiter.recordIpFailure(clientIp);
            throw ex;
        }
        LocalDateTime now = LocalDateTime.now();

        User user = userRepository.findByGoogleSubject(googleUser.subject()).orElse(null);

        if (user == null) {
            User existingByEmail = userRepository.findByEmail(googleUser.email()).orElse(null);
            if (existingByEmail != null) {
                if (existingByEmail.getGoogleSubject() != null
                        && !existingByEmail.getGoogleSubject().equals(googleUser.subject())) {
                    throw new ResourceConflictException(
                            "This email is already linked to a different Google account"
                    );
                }
                existingByEmail.setGoogleSubject(googleUser.subject());
                existingByEmail.setEmailVerified(true);
                if (existingByEmail.getPassword() != null && !existingByEmail.getPassword().isBlank()) {
                    existingByEmail.setAuthProvider("LOCAL_GOOGLE");
                } else {
                    existingByEmail.setAuthProvider("GOOGLE");
                }
                existingByEmail.setUpdatedAt(now);
                user = userRepository.save(existingByEmail);
            } else {
                User newUser = new User();
                newUser.setName(googleUser.name());
                newUser.setEmail(googleUser.email());
                newUser.setPassword(null);
                newUser.setAuthProvider("GOOGLE");
                newUser.setGoogleSubject(googleUser.subject());
                newUser.setEmailVerified(true);
                newUser.setCreatedAt(now);
                newUser.setUpdatedAt(now);
                user = userRepository.save(newUser);
            }
        }

        return toAuthResponse(user);
    }

    private AuthResponse toAuthResponse(User user) {
        String token = jwtService.generateToken(user.getEmail(), user.getTokenVersion());
        return new AuthResponse(
                token,
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getPhoneNumber(),
                user.getAvatarImageId(),
                user.getTotalPoints()
        );
    }
}