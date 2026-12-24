package org.folio.service.audit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.folio.rest.jaxrs.model.Organization;
import org.folio.rest.jaxrs.model.OrganizationAuditEvent;
import org.folio.rest.jaxrs.model.OutboxEventLog;
import org.folio.rest.jaxrs.model.OutboxEventLog.EntityType;
import org.junit.jupiter.api.Test;

import io.vertx.core.Future;
import io.vertx.core.json.Json;

public class AuditOutboxServiceTest {

  private final AuditOutboxService service = new AuditOutboxService(null, null);

  @Test
  void decodesWrapperPayloadWithBothEntities() {
    var current = organization("Vendor New");
    var original = organization("Vendor Old");
    var payload = Json.encode(AuditEntityWrapper.of(current, original));

    AuditEntityWrapper<Organization> result = service.decodePayload(payload, Organization.class);

    assertNotNull(result.getEntity());
    assertEquals("Vendor New", result.getEntity().getName());
    assertNotNull(result.getOriginalEntity());
    assertEquals("Vendor Old", result.getOriginalEntity().getName());
  }

  @Test
  void decodesWrapperPayloadWithNullOriginal() {
    var current = organization("Vendor");
    var payload = Json.encode(AuditEntityWrapper.of(current, null));

    AuditEntityWrapper<Organization> result = service.decodePayload(payload, Organization.class);

    assertEquals("Vendor", result.getEntity().getName());
    assertNull(result.getOriginalEntity());
  }

  @Test
  void fallsBackToBareEntityForLegacyPayload() {
    var current = organization("Legacy Vendor");
    var legacyPayload = Json.encode(current);

    AuditEntityWrapper<Organization> result = service.decodePayload(legacyPayload, Organization.class);

    assertNotNull(result.getEntity());
    assertEquals("Legacy Vendor", result.getEntity().getName());
    assertNull(result.getOriginalEntity());
  }

  @Test
  void sendsEventWithIdOfItsOutboxLogOnEveryAttempt() {
    var sentEventIds = new ArrayList<String>();
    var producer = new AuditEventProducer(null) {
      @Override
      public Future<Void> sendOrganizationEvent(String eventId, Organization organization, Organization originalOrganization,
                                                OrganizationAuditEvent.Action eventAction, Map<String, String> okapiHeaders) {
        sentEventIds.add(eventId);
        return Future.succeededFuture();
      }
    };
    var outboxService = new AuditOutboxService(null, producer);
    var eventLog = new OutboxEventLog()
      .withEventId(UUID.randomUUID().toString())
      .withEntityType(EntityType.ORGANIZATION)
      .withAction(OrganizationAuditEvent.Action.EDIT.value())
      .withPayload(Json.encode(AuditEntityWrapper.of(organization("Vendor New"), organization("Vendor Old"))));

    outboxService.sendEventLogsToKafka(List.of(eventLog), Map.of());
    outboxService.sendEventLogsToKafka(List.of(eventLog), Map.of());

    assertEquals(List.of(eventLog.getEventId(), eventLog.getEventId()), sentEventIds);
  }

  private Organization organization(String name) {
    return new Organization()
      .withId(UUID.randomUUID().toString())
      .withName(name);
  }

}
