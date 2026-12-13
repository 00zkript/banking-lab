package com.banking.lab05;

import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;

@Path("/api/lab05/reports")
@Produces(MediaType.APPLICATION_JSON)
public class ReportResource {

    private final ReportService service;

    public ReportResource(ReportService service) {
        this.service = service;
    }

    @GET
    public ReportRun report(
        @QueryParam("strategy") @DefaultValue("FOR") String strategy,
        @QueryParam("size") @DefaultValue("1000") int size
    ) {
        return service.report(strategy, size);
    }
}
