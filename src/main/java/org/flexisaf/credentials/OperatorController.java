package org.flexisaf.credentials;

import java.util.Map;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.*;

/** Authenticated live run monitor and durable stop/resume endpoints, available privately. */
@RestController
@Profile("private")
@RequestMapping("/api/operator")
class OperatorController {
    private final WorkerControl control;
    private final IssuerAccess access;
    OperatorController(WorkerControl control,IssuerAccess access) { this.control=control;this.access=access; }

    @GetMapping("/runs")
    Map<String,Object> monitor(@RequestHeader(value="Authorization",defaultValue="") String auth) {
        access.requireOperator(auth);return control.monitor();
    }
    @GetMapping("/runs/{id}")
    Map<String,Object> trace(@PathVariable String id,@RequestHeader(value="Authorization",defaultValue="") String auth) {
        access.requireOperator(auth);
        return control.trace(CredentialRequest.uuid(id));
    }
    @PostMapping("/stop")
    WorkerControl.State stop(@RequestHeader(value="Authorization",defaultValue="") String auth) {
        access.requireOperator(auth);return control.setEnabled(false);
    }
    @PostMapping("/resume")
    WorkerControl.State resume(@RequestHeader(value="Authorization",defaultValue="") String auth) {
        access.requireOperator(auth);return control.setEnabled(true);
    }
}
