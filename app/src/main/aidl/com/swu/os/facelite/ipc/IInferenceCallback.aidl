package com.swu.os.facelite.ipc;

oneway interface IInferenceCallback {
    void onResult(String resultJson);
    void onError(long requestId, int errorCode, String message);
}
