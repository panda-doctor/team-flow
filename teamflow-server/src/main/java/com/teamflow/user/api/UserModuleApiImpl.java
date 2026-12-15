package com.teamflow.user.api;

import com.teamflow.user.entity.UserEntity;
import com.teamflow.user.mapper.UserMapper;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
public class UserModuleApiImpl implements UserModuleApi {

    private final UserMapper mapper;

    public UserModuleApiImpl(UserMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public Optional<UserEntity> findById(Long id) {
        return mapper.findById(id);
    }

    @Override
    public Optional<UserEntity> findByEmail(String email) {
        return mapper.findByEmail(email);
    }

    @Override
    public int insert(UserEntity user) {
        return mapper.insert(user);
    }
}
