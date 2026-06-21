package com.demo.redisusercache.user;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadLocalRandom;

@Component
@Slf4j
@RequiredArgsConstructor
public class UserSimulator {

    private final UserService userService;

    @Value("${simulator.requests-per-second}")
    private int requestsPerSecond;

    @Value("${simulator.read-ratio}")
    private double readRatio;

    @Value("${simulator.seed-users}")
    private int seedUsers;

    private final List<String> userIds = new CopyOnWriteArrayList<>();
    private final ExecutorService executor = Executors.newFixedThreadPool(50);

    private static final String[] NAMES = {"Alice", "Bob", "Charlie", "Diana", "Eve", "Frank", "Grace", "Henry"};
    private static final String[] DOMAINS = {"gmail.com", "yahoo.com", "hotmail.com", "outlook.com"};

    @PostConstruct
    public void seedUsers() {
        for (int i = 0; i < seedUsers; i++) {
            String name = NAMES[i % NAMES.length] + i;
            String email = name.toLowerCase() + "@" + DOMAINS[i % DOMAINS.length];
            int age = 20 + (i % 50);
            User user = userService.createUser(name, email, age);
            userIds.add(user.getId());
        }
        log.info("Seeded {} users into Postgres (cache empty — will populate on first read)", seedUsers);
    }

    @Scheduled(fixedRate = 1000)
    public void simulate() {
        if (userIds.isEmpty()) return;
        for (int i = 0; i < requestsPerSecond; i++) {
            executor.submit(this::runOneOperation);
        }
    }

    private void runOneOperation() {
        try {
            String userId = userIds.get(ThreadLocalRandom.current().nextInt(userIds.size()));
            if (ThreadLocalRandom.current().nextDouble() < readRatio) {
                userService.getUser(userId);
            } else {
                String newName = NAMES[ThreadLocalRandom.current().nextInt(NAMES.length)]
                        + ThreadLocalRandom.current().nextInt(1000);
                int newAge = 20 + ThreadLocalRandom.current().nextInt(50);
                userService.updateUser(userId, newName, newName.toLowerCase() + "@gmail.com", newAge);
            }
        } catch (Exception e) {
            log.debug("Simulator error: {}", e.getMessage());
        }
    }
}
