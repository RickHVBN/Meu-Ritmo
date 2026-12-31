package com.meuritmo.app;

import android.app.Activity;
import android.os.Bundle;
import android.widget.ScrollView;
import android.widget.TextView;

public class ExplicacaoActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        TextView texto = new TextView(this);
        int p = Math.round(20 * getResources().getDisplayMetrics().density);
        texto.setPadding(p, p, p, p);
        texto.setTextSize(16);
        texto.setLineSpacing(0, 1.3f);
        texto.setText("O Meu Ritmo pede acesso à Conexão Saúde para preencher, neste celular, os cartões de passos, distância, calorias, treino, sono, frequência cardíaca, peso, altura, oxigênio e água.\n\nA leitura acontece quando você abre o app. Desligar a sincronização pausa essa leitura e não apaga a permissão.\n\nOs dados ficam no aparelho. Esta versão não envia o que você registra no Meu Ritmo de volta para a Conexão Saúde.");
        ScrollView scroll = new ScrollView(this);
        scroll.addView(texto);
        setContentView(scroll);
    }
}
