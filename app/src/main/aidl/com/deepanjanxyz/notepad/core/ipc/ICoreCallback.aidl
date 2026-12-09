package com.deepanjanxyz.notepad.core.ipc;

interface ICoreCallback {
    void onNetworkResponse(
        String requestId,
        int statusCode,
        String headersJson,
        in byte[] body
    );

    void onInstallPrompted(String requestId, String versionLabel);

    void onCapabilityResult(
        String capability,
        String requestId,
        int status,
        String payloadJson
    );

    void onError(String requestId, int errorCode, String message);
}
