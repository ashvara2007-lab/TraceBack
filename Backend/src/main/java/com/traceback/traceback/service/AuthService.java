package com.traceback.traceback.service;

import com.traceback.traceback.dto.AuthResponse;
import com.traceback.traceback.dto.LoginRequest;
import com.traceback.traceback.dto.RegisterRequest;
import com.traceback.traceback.exception.DuplicateEmailException;
import com.traceback.traceback.exception.ResourceConflictException;
import com.traceback.traceback.model.User;
import com.traceback.traceback.repository.UserRepository;
import com.traceback.traceback.security.JwtService;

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

    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            AuthenticationManager authenticationManager
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.authenticationManager = authenticationManager;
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
        user.setCreatedAt(now);
        user.setUpdatedAt(now);

        User savedUser = userRepository.save(user);

        String token = jwtService.generateToken(savedUser.getEmail());

        return new AuthResponse(
                token,
                savedUser.getId(),
                savedUser.getName(),
                savedUser.getEmail(),
                savedUser.getPhoneNumber(),
                savedUser.getAvatarImageId(),
                savedUser.getTotalPoints()
        );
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