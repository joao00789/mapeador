package com.b13.mapper;

// Chamado pelo serviço do Shizuku para o app desenhar o cursor.
oneway interface IB13Callback {
    void onState(float x, float y, boolean aim, boolean paused);
}
