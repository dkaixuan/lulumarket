package com.lulu.market.projects.lulumarket.order;

import com.lulu.market.projects.lulumarket.order.entity.OrderRecord;
import com.lulu.market.projects.lulumarket.order.repository.OrderRecordRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/orders")
@RequiredArgsConstructor
public class OrderController {

    private final OrderRecordRepository orderRepo;

    @GetMapping("/buyer/{address}")
    public List<OrderRecord> getByBuyer(@PathVariable String address) {
        return orderRepo.findByBuyerIgnoreCaseOrderByCreatedAtDesc(address);
    }
}
