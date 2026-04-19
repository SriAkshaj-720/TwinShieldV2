package com.twinshield.service;
import com.twinshield.dto.*;
import java.util.List;

public interface UserService {
    List<UserDTO> getAllUsers();
    UserDTO getUserById(Long id);
    UserDTO createUser(String name, String email, String password, String phone);
    LoginResponseDTO login(String email, String password);
}
