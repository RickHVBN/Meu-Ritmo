package com.meuritmo.app;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

import com.meuritmo.app.nativo.NativoActivity;

/** Atalhos antigos do ícone HTML abrem a versão em Kotlin. */
public class MainActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Intent abre = new Intent(this, NativoActivity.class);
        abre.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        if (getIntent() != null && getIntent().getExtras() != null) abre.putExtras(getIntent());
        startActivity(abre);
        finish();
    }
}
