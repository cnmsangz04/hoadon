package vn.hoadon.services;

import org.springframework.web.multipart.MultipartFile;
import vn.hoadon.dto.user.UserDto;
import vn.hoadon.entity.UserEntity;

import java.util.Optional;

public interface UserService {
    Optional<UserEntity> findByUsername(String username);
    Optional<UserEntity> findByEmail(String email);

    UserDto getCurrentUserInfo();

    UserDto updateCurrentUser(UserDto update);

    UserDto updateAvatar(MultipartFile avatar);

    void changePassword(String currentPassword, String newPassword);
}
