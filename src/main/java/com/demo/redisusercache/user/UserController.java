package com.demo.redisusercache.user;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public User createUser(@Valid @RequestBody CreateUserRequest request) {
        return userService.createUser(request.name(), request.email(), request.age());
    }

    @GetMapping("/{id}")
    public User getUser(@PathVariable String id) {
        return userService.getUser(id);
    }

    @PutMapping("/{id}")
    public User updateUser(@PathVariable String id, @Valid @RequestBody UpdateUserRequest request) {
        return userService.updateUser(id, request.name(), request.email(), request.age());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteUser(@PathVariable String id) {
        userService.deleteUser(id);
    }

    @GetMapping("/cache/stats")
    public UserService.CacheStats cacheStats() {
        return userService.getStats();
    }

    public record CreateUserRequest(
            @NotBlank String name,
            @NotBlank @Email String email,
            @NotNull @Min(1) @Max(120) Integer age
    ) {}

    public record UpdateUserRequest(
            @NotBlank String name,
            @NotBlank @Email String email,
            @NotNull @Min(1) @Max(120) Integer age
    ) {}
}
