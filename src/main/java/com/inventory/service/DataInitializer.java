package com.inventory.service;

import com.inventory.entity.Role;
import com.inventory.entity.User;
import com.inventory.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class DataInitializer implements CommandLineRunner {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Override
    @Transactional
    public void run(String... args) throws Exception {
        userRepository.findAll().stream()
                .filter(user -> user.getRole() == null)
                .forEach(user -> user.setRole(Role.STAFF));

        User admin = userRepository.findByUsername("admin").orElseGet(User::new);
        admin.setUsername("admin");
        admin.setPassword(passwordEncoder.encode("123"));
        admin.setEmail("admin@inventory.com");
        admin.setFullName("System Admin");
        admin.setRole(Role.ADMIN);
        admin.setEnabled(true);
        userRepository.save(admin);

        userRepository.findByUsername("manager").orElseGet(() -> {
            User manager = new User();
            manager.setUsername("manager");
            manager.setPassword(passwordEncoder.encode("manager123"));
            manager.setEmail("manager@inventory.com");
            manager.setFullName("Operations Manager");
            manager.setRole(Role.MANAGER);
            manager.setEnabled(true);
            return userRepository.save(manager);
        });

        userRepository.findByUsername("staff").orElseGet(() -> {
            User staff = new User();
            staff.setUsername("staff");
            staff.setPassword(passwordEncoder.encode("staff123"));
            staff.setEmail("staff@inventory.com");
            staff.setFullName("Sales Staff");
            staff.setRole(Role.STAFF);
            staff.setEnabled(true);
            return userRepository.save(staff);
        });
    }
}
