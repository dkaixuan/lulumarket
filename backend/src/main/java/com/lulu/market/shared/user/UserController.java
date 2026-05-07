package com.lulu.market.shared.user;

import com.lulu.market.shared.user.entity.User;
import com.lulu.market.shared.user.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    @GetMapping("/me")
    public User getMe(@AuthenticationPrincipal String address) {
        return userService.getByAddress(address);
    }
}
