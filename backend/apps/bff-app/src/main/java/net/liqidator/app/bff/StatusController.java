package net.liqidator.app.bff;
import net.liqidator.app.bff.gateway.ChannelGateway;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
@RestController class StatusController { private final ChannelGateway gateway;
StatusController(ChannelGateway gateway){this.gateway=gateway;}
@GetMapping("/api/status") String status(){return gateway.name();} }
