package com.kmu.yunling.service;

import com.kmu.yunling.entity.User;
import com.kmu.yunling.repository.UserRepository;
import org.springframework.stereotype.Service;

@Service
public class AuthService {

    private final UserRepository userRepository;

    public AuthService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public User register(String username, String password, String nickname) {
        User user = new User();
        user.setUsername(username);

        // TODO 1-2：改成 user.setPasswordHash(passwordEncoder.encode(password));
        user.setPasswordHash(password);

        user.setNickname(nickname == null || nickname.isBlank() ? username : nickname);

        return userRepository.save(user);
    }
}