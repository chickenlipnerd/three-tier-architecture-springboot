package com.threetier.service;

import com.threetier.dto.AuthResponseDTO;
import com.threetier.dto.LoginDTO;
import com.threetier.dto.RegisterDTO;

public interface AuthService {
    AuthResponseDTO register(RegisterDTO dto);
    AuthResponseDTO login(LoginDTO dto);
}
