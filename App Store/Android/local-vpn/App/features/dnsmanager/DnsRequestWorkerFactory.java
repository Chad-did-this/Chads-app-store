package com.chads.localvpn.vpn;

import com.chads.localvpn.data.NetworkLimits;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

final class DnsRequestWorkerFactory {

    private static final long NO_EXTRA_WORKER_KEEP_ALIVE_SECONDS = 0;

    private DnsRequestWorkerFactory() {}

    static ThreadPoolExecutor createDnsRequestWorkers() {

        return new ThreadPoolExecutor(
            NetworkLimits.DNS_WORKERS,
            NetworkLimits.DNS_WORKERS,
            NO_EXTRA_WORKER_KEEP_ALIVE_SECONDS,
            TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(NetworkLimits.DNS_QUEUE_CAPACITY),
            new ThreadPoolExecutor.AbortPolicy());
    }
}
