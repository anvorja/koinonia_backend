package com.koinonia.notices.api;

import com.koinonia.notices.usecase.ManageDevicesUseCase;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.security.Principal;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The identifier travels in the body, so it stays out of the access logs. */
@RestController
@RequestMapping("/api/v1/me/device")
class DeviceController {
    private final ManageDevicesUseCase manageDevices;

    DeviceController(ManageDevicesUseCase manageDevices) {
        this.manageDevices = manageDevices;
    }

    @PutMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void register(Principal principal, @Valid @RequestBody DeviceRequest request) {
        manageDevices.register(principal.getName(), request.token());
    }

    @PostMapping("/removal")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void forget(Principal principal, @Valid @RequestBody DeviceRequest request) {
        manageDevices.forget(principal.getName(), request.token());
    }

    record DeviceRequest(
            @NotBlank(message = "Falta el identificador del celular.")
            @Size(max = 1000, message = "El identificador del celular es demasiado largo.") String token) {
        /** Without the identifier. */
        @Override
        public String toString() {
            return "DeviceRequest";
        }
    }
}
