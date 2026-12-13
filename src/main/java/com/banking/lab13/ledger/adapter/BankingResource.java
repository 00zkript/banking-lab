package com.banking.lab13.ledger.adapter;

import com.banking.lab13.ledger.application.BankingService;
import com.banking.lab13.ledger.domain.*;
import com.banking.lab13.ledger.port.Ledger;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.*;
import java.math.BigDecimal;
import java.util.*;

@Path("/api/lab13")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class BankingResource {

    private final BankingService bank;

    public BankingResource(BankingService bank) {
        this.bank = bank;
    }

    @POST
    @Path("/accounts")
    public Response open(@NotNull @Valid Open request, @Context UriInfo uri) {
        Account account = bank.open(request.owner());
        return Response.created(
            uri.getAbsolutePathBuilder().path(account.id().toString()).build()
        )
            .entity(account)
            .build();
    }

    @GET
    @Path("/accounts/{id}")
    public Account account(@PathParam("id") UUID id) {
        return bank.account(id);
    }

    @POST
    @Path("/accounts/{id}/deposits")
    public Response deposit(
        @PathParam("id") UUID id,
        @HeaderParam("X-Client-Id") String client,
        @HeaderParam("Idempotency-Key") String key,
        @NotNull @Valid Amount request
    ) {
        return result(
            bank.execute(
                client,
                key,
                new BankCommand(
                    BankCommand.Kind.DEPOSIT,
                    null,
                    id,
                    request.money()
                )
            )
        );
    }

    @POST
    @Path("/accounts/{id}/withdrawals")
    public Response withdraw(
        @PathParam("id") UUID id,
        @HeaderParam("X-Client-Id") String client,
        @HeaderParam("Idempotency-Key") String key,
        @NotNull @Valid Amount request
    ) {
        return result(
            bank.execute(
                client,
                key,
                new BankCommand(
                    BankCommand.Kind.WITHDRAWAL,
                    id,
                    null,
                    request.money()
                )
            )
        );
    }

    @POST
    @Path("/transfers")
    public Response transfer(
        @HeaderParam("X-Client-Id") String client,
        @HeaderParam("Idempotency-Key") String key,
        @NotNull @Valid Transfer request
    ) {
        return result(
            bank.execute(
                client,
                key,
                new BankCommand(
                    BankCommand.Kind.TRANSFER,
                    request.sourceId(),
                    request.targetId(),
                    new Money(request.amount(), request.currency())
                )
            )
        );
    }

    @GET
    @Path("/accounts/{id}/history")
    public List<Ledger.Movement> history(
        @PathParam("id") UUID id,
        @QueryParam("limit") @DefaultValue("20") int limit
    ) {
        return bank.history(id, limit);
    }

    @GET
    @Path("/reports")
    public Ledger.Report report() {
        return bank.report();
    }

    private Response result(BankingService.Result result) {
        return Response.status(201)
            .header("Idempotency-Replayed", result.replayed())
            .entity(result.receipt())
            .build();
    }

    public record Open(@NotBlank @Size(max = 100) String owner) {}

    public record Amount(@NotNull BigDecimal amount, @NotNull String currency) {
        public Money money() {
            return new Money(amount, currency);
        }
    }

    public record Transfer(
        @NotNull UUID sourceId,
        @NotNull UUID targetId,
        @NotNull BigDecimal amount,
        @NotNull String currency
    ) {}
}
