package com.twinshield.controller;
import com.twinshield.dto.LoginRequestDTO;
import com.twinshield.dto.LoginResponseDTO;
import com.twinshield.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@CrossOrigin(origins = "*")
public class AuthController {
    @Autowired private UserService userService;

    @PostMapping("/login")
    public ResponseEntity<LoginResponseDTO> login(@RequestBody LoginRequestDTO req) {
        LoginResponseDTO resp = userService.login(req.getEmail(), req.getPassword());
        return ResponseEntity.ok(resp);
    }
}
