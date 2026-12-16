package com.traceback.traceback.service;

import com.traceback.traceback.dto.AuthResponse;
import com.traceback.traceback.dto.LoginRequest;
import com.traceback.traceback.dto.RegisterRequest;
import com.traceback.traceback.exception.DuplicateEmailException;
import com.traceback.traceback.exception.ResourceConflictException;
import com.traceback.traceback.model.User;
import com.traceback.traceback.repository.UserRepository;
import com.traceback.traceback.security.JwtService;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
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

    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            AuthenticationManager authenticationManager,
            GoogleAuthService googleAuthService
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.authenticationManager = authenticationManager;
        this.googleAuthService = googleAuthService;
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

        String identifier = request.resolveIdentifier();

        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(
                        identifier,
                        request.getPassword()
                )
        );

        String resolvedEmail = authentication.getName();

        User user = userRepository.findByEmail(resolvedEmail)
                .orElseThrow();

        return toAuthResponse(user);
    }

    public AuthResponse loginWithGoogle(String idToken) {
        GoogleAuthService.GoogleUserInfo googleUser = googleAuthService.verifyIdToken(idToken);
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
        String token = jwtService.generateToken(user.getEmail());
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