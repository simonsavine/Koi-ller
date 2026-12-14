package com.koiller.backend.controller;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.koiller.backend.dto.RunRequest;
import com.koiller.backend.repository.PlayerRepository;
import com.koiller.backend.service.RunService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/runs")
public class RunController {

    public RunController(RunService runService) {
        this.runService = runService;
    }

    private final RunService runService;
    
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public void submitRun(@RequestHeader("X-Auth-Token") String token, @Valid @RequestBody RunRequest req) {
        runService.submitRun(token,req);
    }
}
