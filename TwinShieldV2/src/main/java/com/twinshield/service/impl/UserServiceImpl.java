package com.twinshield.service.impl;

import com.twinshield.dto.LoginResponseDTO;
import com.twinshield.dto.UserDTO;
import com.twinshield.entity.User;
import com.twinshield.exception.ResourceNotFoundException;
import com.twinshield.repository.UserRepository;
import com.twinshield.service.UserService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
@Transactional
public class UserServiceImpl implements UserService {

    private static final Logger logger = LoggerFactory.getLogger(UserServiceImpl.class);

    @Autowired
    private UserRepository userRepository;

    @Override
    @Transactional(readOnly = true)
    public List<UserDTO> getAllUsers() {
        return userRepository.findAll().stream()
                .map(this::toDTO).collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public UserDTO getUserById(Long id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + id));
        return toDTO(user);
    }

    @Override
    public UserDTO createUser(String name, String email, String password, String phone) {
        if (userRepository.existsByEmail(email))
            throw new IllegalArgumentException("Email already registered: " + email);
        User user = new User(name, email, password, phone);
        return toDTO(userRepository.save(user));
    }

    @Override
    @Transactional(readOnly = true)
    public LoginResponseDTO login(String email, String password) {
        logger.info("[TwinShield][Auth] Login attempt: {}", email);

        User user = userRepository.findByEmailAndPassword(email, password)
                .orElse(null);

        if (user == null) {
            logger.warn("[TwinShield][Auth] Failed login for: {}", email);
            return new LoginResponseDTO(false, "Invalid email or password");
        }

        LoginResponseDTO resp = new LoginResponseDTO(true, "Login successful");
        resp.setUserId(user.getId());
        resp.setName(user.getName());
        resp.setEmail(user.getEmail());
        resp.setPhone(user.getPhone());
        resp.setRole(user.getRole() != null ? user.getRole().name() : "USER");
        logger.info("[TwinShield][Auth] Login success: {} (id={})", email, user.getId());
        return resp;
    }

    private UserDTO toDTO(User u) {
        return new UserDTO(u.getId(), u.getName(), u.getEmail(),
                u.getPhone(), u.getCreatedAt());
    }
}
