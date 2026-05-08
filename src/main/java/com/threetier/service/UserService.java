package com.threetier.service;

import com.threetier.dto.UserDTO;
import com.threetier.model.User;

import java.util.List;

public interface UserService {
    List<User> findAll();
    User findById(Long id);
    User create(UserDTO dto);
    User update(Long id, UserDTO dto);
    void delete(Long id);
}
