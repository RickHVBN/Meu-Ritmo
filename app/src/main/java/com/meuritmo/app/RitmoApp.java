package com.meuritmo.app;

import android.app.Application;

public class RitmoApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        RegistroErro.instalar(this);
        Lembretes.canais(this);
    }
}
