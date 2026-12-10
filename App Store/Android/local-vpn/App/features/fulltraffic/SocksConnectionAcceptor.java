package com.chads.localvpn.forward;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.BooleanSupplier;

final class SocksConnectionAcceptor implements Runnable {

    private final ServerSocket listener;
    private final ExecutorService controls;
    private final SocksConnectionAdmission admission;
    private final SocksClientHandler handler;
    private final TrafficForwardingPolicy policy;
    private final BooleanSupplier active;

    SocksConnectionAcceptor(ServerSocket listener, ExecutorService controls,
            SocksConnectionAdmission admission, SocksClientHandler handler,
            TrafficForwardingPolicy policy, BooleanSupplier active) {
        this.listener = listener;
        this.controls = controls;
        this.admission = admission;
        this.handler = handler;
        this.policy = policy;
        this.active = active;
    }

    @Override
    public void run() {
        while (active.getAsBoolean()) {
            try {
                Socket client = listener.accept();

                if (!active.getAsBoolean()) {
                    client.close();
                    break;
                }

                if (!admission.admit(client)) {
                    policy.failure(NetworkFailureReason.ADMISSION_FULL);
                    client.close();
                    continue;
                }

                try {
                    controls.execute(() -> {
                        try {
                            handler.handle(client);
                        } finally {
                            admission.release(client);
                        }
                    });
                } catch (RejectedExecutionException rejected) {
                    admission.remove(client);
                    client.close();
                    admission.releaseSlot();
                }
            } catch (IOException error) {
                if (active.getAsBoolean()) {
                    policy.failure(NetworkFailureReason.PROXY_LISTENER_FAILED);
                }
                break;
            }
        }
    }
}
