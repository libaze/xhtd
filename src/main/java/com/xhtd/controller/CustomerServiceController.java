package com.xhtd.controller;

import com.xhtd.aiservice.CustomerService;
import com.xhtd.utils.UserHolder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;

@RestController
@RequestMapping("/ai/customer")
public class CustomerServiceController {

    @Autowired
    private CustomerService customerService;

    @GetMapping("/chat")
    public Flux<String> chat(@RequestParam String message) {
        Long userId = UserHolder.getUser().getId();
        String memoryId = userId != null ? userId.toString() : "guest_" + System.currentTimeMillis();
        return customerService.chat(memoryId, message);
    }
}
