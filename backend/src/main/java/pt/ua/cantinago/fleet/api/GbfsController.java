package pt.ua.cantinago.fleet.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.ForwardedHeaderUtils;
import pt.ua.cantinago.fleet.gbfs.GbfsFeed;
import pt.ua.cantinago.fleet.gbfs.GbfsService;

/**
 * SCRUM-1131 (US8.4): the public GBFS v3.0 feed of the stations and e-bikes. No login; any site may
 * read it (CORS), as GBFS recommends.
 */
@Tag(name = "GBFS",
        description = "Feed público GBFS v3.0 das estações e e-bikes, para qualquer aplicação de mobilidade (US8.4)")
@RestController
@RequestMapping("/api/gbfs")
public class GbfsController {

    private final GbfsService gbfs;

    public GbfsController(GbfsService gbfs) {
        this.gbfs = gbfs;
    }

    @Operation(summary = "Ficheiro do feed GBFS (US8.4)",
            description = "Um dos ficheiros GBFS v3.0. Começar por gbfs.json, que lista os outros. Aberto a "
                + "qualquer site (CORS).")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "404", description = "Não existe esse ficheiro GBFS")
    @SecurityRequirements
    @GetMapping("/{name}.json")
    public ResponseEntity<Object> feed(
            @Parameter(description = "Nome do ficheiro, sem .json", schema = @Schema(allowableValues = {
                "gbfs", "system_information", "vehicle_types", "station_information", "station_status"}))
            @PathVariable String name,
            HttpServletRequest request) {
        GbfsFeed feed = gbfs.feed(baseUrl(request));
        Object document = switch (name) {
            case "gbfs" -> feed.discovery();
            case "system_information" -> feed.systemInformation();
            case "vehicle_types" -> feed.vehicleTypes();
            case "station_information" -> feed.stationInformation();
            case "station_status" -> feed.stationStatus();
            default -> throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No GBFS feed " + name);
        };
        return ResponseEntity.ok().header("Access-Control-Allow-Origin", "*").body(document);
    }

    /** The address the client used: behind Nginx, from the X-Forwarded-* headers it sets. */
    private static String baseUrl(HttpServletRequest request) {
        URI uri = URI.create(request.getRequestURL().toString());
        return ForwardedHeaderUtils.adaptFromForwardedHeaders(uri, new ServletServerHttpRequest(request).getHeaders())
                .replacePath(request.getContextPath() + "/api/gbfs")
                .replaceQuery(null)
                .build()
                .toUriString();
    }
}
