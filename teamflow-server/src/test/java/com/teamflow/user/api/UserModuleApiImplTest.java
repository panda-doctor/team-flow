package com.teamflow.user.api;

import com.teamflow.user.entity.UserEntity;
import com.teamflow.user.mapper.UserMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserModuleApiImplTest {

    @Mock
    private UserMapper mapper;

    @Test
    void delegatesUserLookupsAndInsert() {
        UserModuleApi api = new UserModuleApiImpl(mapper);
        UserEntity user = new UserEntity();
        user.setId(7L);
        when(mapper.findById(7L)).thenReturn(Optional.of(user));
        when(mapper.findByEmail("alice@example.com")).thenReturn(Optional.of(user));
        when(mapper.insert(user)).thenReturn(1);

        assertEquals(7L, api.findById(7L).orElseThrow().getId());
        assertEquals(7L, api.findByEmail("alice@example.com").orElseThrow().getId());
        assertEquals(1, api.insert(user));

        verify(mapper).findById(7L);
        verify(mapper).findByEmail("alice@example.com");
        verify(mapper).insert(user);
    }
}
