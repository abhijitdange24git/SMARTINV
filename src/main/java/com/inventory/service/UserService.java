package com.inventory.service;

import com.inventory.dto.UserDTO;
import com.inventory.entity.Role;
import com.inventory.entity.Supplier;
import com.inventory.entity.User;
import com.inventory.repository.SupplierRepository;
import com.inventory.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;

@Service
@SuppressWarnings("null")
public class UserService {
    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private SupplierRepository supplierRepository;

    @Transactional
    public void registerNewUser(UserDTO userDTO) {
        if (userRepository.findByUsername(userDTO.getUsername()).isPresent()) {
            throw new RuntimeException("Username already exists");
        }

        User user = new User();
        user.setUsername(userDTO.getUsername());
        user.setPassword(passwordEncoder.encode(userDTO.getPassword()));
        user.setEmail(userDTO.getEmail());
        user.setFullName(userDTO.getFullName());
        user.setRole(Role.STAFF);
        user.setEnabled(true);

        userRepository.save(user);
    }

    @Transactional(readOnly = true)
    public List<User> getAllUsers() {
        return userRepository.findAll().stream()
                .sorted(Comparator.comparingInt((User user) -> roleSortOrder(user.getRole()))
                        .thenComparing(user -> safeLower(user.getFullName()))
                        .thenComparing(user -> safeLower(user.getUsername())))
                .toList();
    }

    @Transactional
    public User createUser(UserDTO userDTO) {
        if (userRepository.findByUsername(userDTO.getUsername()).isPresent()) {
            throw new RuntimeException("Username already exists");
        }
        if (userRepository.findByEmail(userDTO.getEmail()).isPresent()) {
            throw new RuntimeException("Email already exists");
        }

        User user = new User();
        user.setUsername(userDTO.getUsername());
        user.setPassword(passwordEncoder.encode(userDTO.getPassword()));
        user.setEmail(userDTO.getEmail());
        user.setFullName(userDTO.getFullName());
        Role targetRole = userDTO.getRole() != null ? userDTO.getRole() : Role.STAFF;
        user.setRole(targetRole);
        user.setSupplier(resolveSupplierAssignment(userDTO, targetRole));
        user.setEnabled(userDTO.isEnabled());
        return userRepository.save(user);
    }

    @Transactional
    public void updateUserRole(Long userId, Role role, Long supplierId, boolean enabled) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("User not found"));
        user.setRole(role);
        user.setSupplier(role == Role.SUPPLIER
                ? supplierRepository.findById(supplierId != null ? supplierId : -1L)
                        .orElseThrow(() -> new RuntimeException("Supplier role requires an assigned supplier profile"))
                : null);
        user.setEnabled(enabled);
        userRepository.save(user);
    }

    @Transactional
    public void deleteUser(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("User not found"));
        if ("admin".equalsIgnoreCase(user.getUsername())) {
            throw new RuntimeException("Default admin user cannot be deleted");
        }
        userRepository.delete(user);
    }

    @Transactional
    public void resetUserPassword(Long userId, String newPassword) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("User not found"));
        if (newPassword == null || newPassword.isBlank()) {
            throw new RuntimeException("New password is required");
        }
        user.setPassword(passwordEncoder.encode(newPassword));
        userRepository.save(user);
    }

    private Supplier resolveSupplierAssignment(UserDTO userDTO, Role role) {
        if (role != Role.SUPPLIER) {
            return null;
        }
        if (userDTO.getSupplierId() == null) {
            throw new RuntimeException("Supplier role requires an assigned supplier profile");
        }
        return supplierRepository.findById(userDTO.getSupplierId())
                .orElseThrow(() -> new RuntimeException("Assigned supplier not found"));
    }

    private int roleSortOrder(Role role) {
        if (role == null) {
            return 99;
        }
        return switch (role) {
            case ADMIN -> 0;
            case MANAGER -> 1;
            case STAFF -> 2;
            case SUPPLIER -> 3;
        };
    }

    private String safeLower(String value) {
        return value == null ? "" : value.toLowerCase();
    }
}
