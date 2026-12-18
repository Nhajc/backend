package com.nhajc.server.user.service;

import com.nhajc.server.user.dto.ProfileRequest;
import com.nhajc.server.user.dto.UserResponse;
import org.springframework.web.multipart.MultipartFile;

public interface UserService {
    UserResponse me(String subject);

    UserResponse updateProfile(String subject, ProfileRequest request, MultipartFile file);
}
