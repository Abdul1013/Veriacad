package org.flexisaf.credentials;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/** Private session endpoints. Student registration cannot select a role or an institution. */
@RestController
@Profile("private")
@RequestMapping("/api/v1/auth")
class CampusAuthController {
    private final CampusSessions sessions;
    CampusAuthController(CampusSessions sessions) { this.sessions=sessions; }
    @PostMapping("/students")
    @ResponseStatus(HttpStatus.CREATED)
    void register(HttpServletRequest request) {
        var body=CampusInput.fields(request,"email","password");
        sessions.register(CampusInput.text(body,"email",3,254),CampusInput.text(body,"password",12,128));
    }
    @PostMapping("/login")
    CampusSessions.Session login(HttpServletRequest request) {
        var body=CampusInput.fields(request,"email","password");
        return sessions.login(CampusInput.text(body,"email",3,254),CampusInput.text(body,"password",1,128));
    }
    @PostMapping("/refresh")
    CampusSessions.Session refresh(HttpServletRequest request) {
        var body=CampusInput.fields(request,"refreshToken");
        return sessions.refresh(CampusInput.text(body,"refreshToken",43,43)).orElseThrow(CampusIdentity::unauthorized);
    }
}
