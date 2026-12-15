package com.teamflow.user.api;

import com.teamflow.user.entity.UserEntity;

import java.util.Optional;

/**
 * 用户模块跨模块 API。其他模块只能通过本接口查询或创建用户，不得直接访问 UserMapper。
 */
public interface UserModuleApi {

    Optional<UserEntity> findById(Long id);

    Optional<UserEntity> findByEmail(String email);

    int insert(UserEntity user);
}
