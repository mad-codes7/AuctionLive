# STOMP transport
Experimental read-only endpoint /ws/stomp, room subscriptions /topic/rooms/{uuid}, personal destination reserved. Existing native /ws remains the frontend transport until browser integration is verified. Outbound session headers and broker delivery must be validated by runtime tests. No client SEND permitted.
