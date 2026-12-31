package com.meuritmo.app;

import android.app.Application;

public class RitmoApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        Lembretes.canais(this);
    }
}
