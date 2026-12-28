package com.ridealert.fleet.application;

import com.ridealert.alert.domain.AlertChangedEvent;
import com.ridealert.fatigue.domain.FatigueEventRecordedEvent;
import com.ridealert.trip.domain.TripStatusChangedEvent;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class RealtimeEventBroadcaster {

    private final SimpMessagingTemplate messagingTemplate;

    public RealtimeEventBroadcaster(SimpMessagingTemplate messagingTemplate) {
        this.messagingTemplate = messagingTemplate;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onFatigueEvent(FatigueEventRecordedEvent event) {
        String destination = "/topic/companies/" + event.companyId() + "/events";
        messagingTemplate.convertAndSend(destination, event);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onTripStatusChanged(TripStatusChangedEvent event) {
        String destination = "/topic/companies/" + event.companyId() + "/trips";
        messagingTemplate.convertAndSend(destination, event);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onAlertChanged(AlertChangedEvent event) {
        String destination = "/topic/companies/" + event.companyId() + "/alerts";
        messagingTemplate.convertAndSend(destination, event);
    }
}
