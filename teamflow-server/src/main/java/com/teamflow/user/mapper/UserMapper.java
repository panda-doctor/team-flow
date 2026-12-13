package com.teamflow.user.mapper;

import com.teamflow.user.entity.UserEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.Optional;

/** users 表的 MyBatis 映射，SQL 见 resources/mapper/UserMapper.xml。 */
@Mapper
public interface UserMapper {

    Optional<UserEntity> findById(@Param("id") Long id);

    Optional<UserEntity> findByEmail(@Param("email") String email);

    int insert(UserEntity user);

    int updateDisplayName(@Param("id") Long id,
                          @Param("displayName") String displayName,
                          @Param("updatedAt") Instant updatedAt);
}
