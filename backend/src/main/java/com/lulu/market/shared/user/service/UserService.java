package com.lulu.market.shared.user.service;

import com.lulu.market.shared.common.util.AddressUtils;
import com.lulu.market.shared.user.entity.User;
import com.lulu.market.shared.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepo;

    @Transactional
    public User findOrCreate(String address) {
        String normalized = AddressUtils.normalize(address);
        return userRepo.findByAddressIgnoreCase(normalized)
            .orElseGet(() -> userRepo.save(User.builder()
                .address(normalized)
                .build()));
    }

    public User getByAddress(String address) {
        return userRepo.findByAddressIgnoreCase(address)
            .orElseThrow(() -> new RuntimeException("User not found: " + address));
    }
}
