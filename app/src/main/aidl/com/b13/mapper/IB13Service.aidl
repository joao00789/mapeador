package com.b13.mapper;

import com.b13.mapper.IB13Callback;

// Serviço que roda no processo do Shizuku (privilégio shell).
// Os métodos que devolvem String retornam "" quando deu certo, ou a mensagem de erro.
interface IB13Service {
    void destroy() = 16777114; // exigido pelo Shizuku

    String prepare(String nativeLibDir) = 1;
    String listDevices() = 2;
    String start(String profile, int screenW, int screenH, IB13Callback cb) = 3;
    void stop() = 4;
    String setProfile(String profile, int screenW, int screenH) = 5;
    String diagnostics() = 6;
    boolean isRunning() = 7;
    int getUid() = 8;
    String captureKey(int op) = 9;
}
