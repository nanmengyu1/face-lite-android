package com.swu.os.facelite.ipc;

import com.swu.os.facelite.ipc.IInferenceCallback;

interface IInferenceService {
    oneway void submitFrame(
        long requestId,
        in byte[] jpegData,
        boolean runHeavyStage,
        boolean recognize,
        String registrationName,
        long frameArrivedNs,
        long binderSentNs,
        IInferenceCallback callback
    );

    void cancel(long requestId);
    String getStatusJson();
    String listTemplateNamesJson();
    boolean deleteTemplate(String name);
    boolean reconfigure(
        int threadCount,
        int queueCapacity,
        int inFlightLimit,
        String edgeFaceVariant,
        String backpressurePolicy,
        int adaptiveLatencyThresholdMs
    );
}
