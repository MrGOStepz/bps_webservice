package com.mrgostepz.bps.webservice.service;

import com.mrgostepz.bps.webservice.dto.LoginRequest;
import com.mrgostepz.bps.webservice.dto.LoginResponse;
import com.mrgostepz.bps.webservice.model.Staff;
import com.mrgostepz.bps.webservice.repository.StaffRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Set;

@Service
public class AuthService {

    private static final Logger logger = LoggerFactory.getLogger(AuthService.class);
    private static final String INACTIVE_MESSAGE =
            "Your account has been deactivated. Please contact an administrator.";
    private final StaffRepository staffRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private static final Set<String> ROLES = Set.of("ADMIN", "SALE", "STAFF", "DELIVERY");

    public AuthService(StaffRepository staffRepository, PasswordEncoder passwordEncoder, JwtService jwtService) {
        this.staffRepository = staffRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    public LoginResponse login(LoginRequest request) {
        if (request == null || request.getUsername() == null || request.getUsername().isBlank()
                || request.getPassword() == null || request.getPassword().isBlank()) {
            return failure("Username and password are required");
        }
        String username = request.getUsername().trim();
        var staff = staffRepository.findByUsernameIgnoreCase(username);
        if (staff.isEmpty()) {
            logger.warn("Login rejected for unknown username '{}'", auditUsername(username));
            return failure("Invalid username or password");
        }
        Staff account = staff.get();
        if (!"active".equalsIgnoreCase(account.getStatus())) {
            logger.warn("Login rejected for inactive staff account '{}'", account.getUsername());
            return failure(INACTIVE_MESSAGE);
        }
        if (account.getPassword() == null || !passwordEncoder.matches(request.getPassword(), account.getPassword())
                || account.getRole() == null || !ROLES.contains(account.getRole())) {
            logger.warn("Login rejected for invalid credentials or role for username '{}'", account.getUsername());
            return failure("Invalid username or password");
        }
        return loginResponse(account);
    }

    public LoginResponse guestLogin() {
        return new LoginResponse(true, "DELIVERY", "Guest", "OK",
                jwtService.issue("guest", "DELIVERY", "Guest"), "guest", "active");
    }

    public void logout(String token) {
        jwtService.revoke(token);
    }

    private LoginResponse loginResponse(Staff staff) {
        return new LoginResponse(true, staff.getRole(), staff.getName(), "OK",
                jwtService.issue(staff.getUsername(), staff.getRole(), staff.getName()),
                staff.getUsername(), staff.getStatus());
    }

    private LoginResponse failure(String message) {
        return new LoginResponse(false, null, null, message, null, null, null);
    }

    private String auditUsername(String username) {
        String sanitized = username.replaceAll("[\\p{Cntrl}]", "_");
        return sanitized.length() > 100 ? sanitized.substring(0, 100) : sanitized;
    }
}
