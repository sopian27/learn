package dev.leaklab;

@org.springframework.web.bind.annotation.RestController
public class LeakLabController {
    

    private final LeakLabService leakLabService;

    public LeakLabController(LeakLabService leakLabService) {
        this.leakLabService = leakLabService;
    }

    @org.springframework.web.bind.annotation.GetMapping("/sessions/{userId}")
    public String saveSession(@org.springframework.web.bind.annotation.PathVariable String userId) {
        leakLabService.saveSession(userId);
        return "Session saved for user: " + userId;
    }

}
