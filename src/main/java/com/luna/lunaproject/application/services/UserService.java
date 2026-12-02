package com.luna.lunaproject.application.services;

import com.luna.lunaproject.application.dto.user.UserCreateDto;
import com.luna.lunaproject.application.dto.user.UserResponseDto;
import com.luna.lunaproject.application.dto.user.UserUpdateDto;
import com.luna.lunaproject.application.exceptions.*;
import com.luna.lunaproject.domain.entity.GameList;
import com.luna.lunaproject.domain.entity.User;
import com.luna.lunaproject.domain.enums.ListType;
import com.luna.lunaproject.domain.enums.UserRole;
import com.luna.lunaproject.domain.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final ImageUploadService imageUploadService;
    private final GameListRepository listRepository;
    private final CommentRepository commentRepository;
    private final PostRepository postRepository;
    private final ReportRepository reportRepository;

    public List<UserResponseDto> findAll() {
        List<User> users = userRepository.findAll();
        return users.stream().map(UserResponseDto::new).toList();
    }

    public UserResponseDto createUser(UserCreateDto userCreateDto) {
        if (ReservedUsernames.isReserved(userCreateDto.getUsername())) {
            throw new ReservedUsernameException("Este username é reservado pelo sistema");
        }
        User existing = userRepository.findByUsername(userCreateDto.getUsername());
        if (existing != null && !existing.getId().equals(existing)){
            throw new UsernameAlreadyExistsException("Este username já está sendo utilizado por outro usuario");
        }

        String normalizedEmail = userCreateDto.getEmail().trim().toLowerCase(Locale.ROOT);
        if (userRepository.findByEmailIgnoreCase(normalizedEmail) != null) {
            throw new EmailAlreadyExistsException(
                    "Este e-mail já está cadastrado. Faça login ou use outro e-mail."
            );
        }

        User user = new User();
        user.setUsername(userCreateDto.getUsername());
        user.setEmail(normalizedEmail);
        String encryptedPassword = new BCryptPasswordEncoder().encode(userCreateDto.getPassword());//encriptogata
        user.setPassword(encryptedPassword);
        user.setRole(UserRole.USER);
        User savedUser = userRepository.save(user);
        listRepository.saveAll(List.of(
                GameList.defaultList(savedUser, ListType.WISHLIST, "Quero Jogar"),
                GameList.defaultList(savedUser, ListType.PLAYING,  "Jogando"),
                GameList.defaultList(savedUser, ListType.PLAYED,   "Jogado")
        ));

        return new UserResponseDto(
                savedUser.getId(),
                savedUser.getUsername(),
                savedUser.getRole().getRole()

        );
    }

    public UserResponseDto getUserById(UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));

        return new UserResponseDto(
                user.getId(),
                user.getUsername(),
                user.getProfilePicUrl(),
                user.getBannerUrl(),
                user.getRole().getRole(),
                user.getBio()
        );
    }

    public UserResponseDto updateUser(UUID userId, UserUpdateDto userUpdateDto) {
        validateOwnership(userId);

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));

        String newUsername = userUpdateDto.getUsername();
        if (!newUsername.equals(user.getUsername())) {
            // quem já tem um nome reservado (conta antiga) ainda pode editar o resto; só não pode "trocar para" um
            if (ReservedUsernames.isReserved(newUsername)) {
                throw new ReservedUsernameException("Este username é reservado pelo sistema");
            }
            User existing = userRepository.findByUsername(newUsername);
            if (existing != null && !existing.getId().equals(userId)) {
                throw new UsernameAlreadyExistsException("Username já está em uso");
            }
        }
        user.setUsername(newUsername);

        // update parcial: campo null = "não mexe" (senão editar nome/bio apagava foto e banner)
        if (userUpdateDto.getProfilePicUrl() != null) {
            user.setProfilePicUrl(userUpdateDto.getProfilePicUrl());
        }
        if (userUpdateDto.getBannerUrl() != null) {
            user.setBannerUrl(userUpdateDto.getBannerUrl());
        }
        if (userUpdateDto.getBio() != null) {
            user.setBio(userUpdateDto.getBio());
        }
        User updatedUser = userRepository.save(user);

        return new UserResponseDto(
                updatedUser.getId(),
                updatedUser.getUsername()
        );
    }

    @Transactional
    public String deleteUser(UUID userId) {
        findOrThrow(userId);
        validateOwnership(userId);

        postRepository.findByUserId(userId)
                .forEach(post -> commentRepository.deleteByTargetId(post.getId().toString()));

        postRepository.deleteByUserId(userId);
        commentRepository.deleteByTargetId(userId.toString());
        commentRepository.deleteByAuthorId(userId);
        listRepository.deleteByUserId(userId);
        reportRepository.deleteByAuthorId(userId);
        userRepository.deleteById(userId);
        return "User deleted successfully";
    }

    public UserResponseDto updateProfilePicture(UUID userId, MultipartFile file) {
        validateOwnership(userId);

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));

        String imageUrl = imageUploadService.uploadImage(file); //transforma a img em url
        user.setProfilePicUrl(imageUrl);
        User updatedUser = userRepository.save(user);

        return new UserResponseDto(updatedUser.getId(), updatedUser.getUsername());
    }

    public UserResponseDto updateBanner(UUID userId, MultipartFile file) {
        validateOwnership(userId);

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));

        String imageUrl = imageUploadService.uploadImage(file); //transforma a img em url
        user.setBannerUrl(imageUrl);
        User updatedUser = userRepository.save(user);

        return new UserResponseDto(updatedUser.getId(), updatedUser.getUsername());
    }

    private User findOrThrow(UUID id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User não encontrado com esse id: " + id));
    }

    private void validateOwnership(UUID userId) {
        User authenticatedUser = (User) SecurityContextHolder.getContext().getAuthentication().getPrincipal();

        boolean isOwner = authenticatedUser.getId().equals(userId);
        boolean isAdmin = authenticatedUser.getRole() == UserRole.ADMIN;

        if (!isOwner && !isAdmin) {
            throw new ForbiddenOperationException("Você não tem permissão para alterar este usuário");
        }
    }
}
