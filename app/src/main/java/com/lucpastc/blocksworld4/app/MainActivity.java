package com.lucpastc.blocksworld4.app;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import androidx.appcompat.app.AppCompatActivity;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** @noinspection ALL*/
public class MainActivity extends AppCompatActivity {

    private WebView webView;
    private String serverBaseUrl = "http://192.168.3.37:8080"; // Fallback padrão caso o serv.txt falhe

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        webView = findViewById(R.id.webView);
        webView.getSettings().setJavaScriptEnabled(true);
        webView.setWebViewClient(new WebViewClient());

        // Conecta o JavaScript do HTML com o código Java
        webView.addJavascriptInterface(new WebAppInterface(), "AndroidBridge");

        // 1. Lê o endereço do servidor no arquivo serv.txt dos assets
        carregarServidorDoAssets();

        // 2. Verifica se já existe um login salvo na pasta Android/data/pacote/files/login.txt
        String nomeSalvo = lerArquivoLoginSalvo();

        if (nomeSalvo != null && !nomeSalvo.isEmpty()) {
            // Se já tem o login salvo, carrega o index visualmente e valida no servidor em background
            webView.loadUrl("file:///android_asset/index.html");
            validarNomeNoServidor(nomeSalvo, true);
        } else {
            // Se não tem login salvo, abre a tela index.html para o usuário digitar
            webView.loadUrl("file:///android_asset/index.html");
        }
    }

    private void carregarServidorDoAssets() {
        try {
            InputStream is = getAssets().open("serv.txt");
            BufferedReader reader = new BufferedReader(new InputStreamReader(is));
            String linha = reader.readLine();
            if (linha != null && !linha.trim().isEmpty()) {
                serverBaseUrl = linha.trim();
                if (serverBaseUrl.endsWith("/")) {
                    serverBaseUrl = serverBaseUrl.substring(0, serverBaseUrl.length() - 1);
                }
            }
            reader.close();
            is.close();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private String lerArquivoLoginSalvo() {
        try {
            File diretorio = getExternalFilesDir(null); // Aponta para Android/data/seu.pacote/files/
            if (diretorio != null) {
                File arquivo = new File(diretorio, "login.txt");
                if (arquivo.exists()) {
                    FileInputStream fis = new FileInputStream(arquivo);
                    BufferedReader reader = new BufferedReader(new InputStreamReader(fis));
                    String nome = reader.readLine();
                    reader.close();
                    fis.close();
                    if (nome != null) {
                        return nome.trim();
                    }
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return null;
    }

    private void salvarLoginNoArquivo(String nome) {
        try {
            File diretorio = getExternalFilesDir(null); // Aponta para Android/data/seu.pacote/files/
            if (diretorio != null) {
                if (!diretorio.exists()) {
                    diretorio.mkdirs();
                }
                File arquivo = new File(diretorio, "login.txt");
                FileOutputStream fos = new FileOutputStream(arquivo);
                fos.write(nome.getBytes());
                fos.close();
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    // Classe de ponte chamada pelo JavaScript quando clica em OK
    public class WebAppInterface {
        @JavascriptInterface
        public void verificarUsuario(String nomeDigitado) {
            validarNomeNoServidor(nomeDigitado, false);
        }
    }

    private void validarNomeNoServidor(String nomeJogador, boolean veioDoArquivo) {
        ExecutorService executor = Executors.newSingleThreadExecutor();
        executor.execute(() -> {
            boolean encontrado = false;
            try {
                URL url = new URL(serverBaseUrl + "/v1/login/names.txt");
                HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(3000);
                conn.setReadTimeout(3000);

                if (conn.getResponseCode() == 200) {
                    BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream()));
                    String linha;
                    while ((linha = reader.readLine()) != null) {
                        if (linha.trim().equalsIgnoreCase(nomeJogador.trim())) {
                            encontrado = true;
                            break;
                        }
                    }
                    reader.close();
                }
                conn.disconnect();
            } catch (Exception e) {
                e.printStackTrace();
            }

            boolean finalEncontrado = encontrado;
            new Handler(Looper.getMainLooper()).post(() -> {
                if (finalEncontrado) {
                    // Se foi digitado agora, salva o arquivo login.txt
                    if (!veioDoArquivo) {
                        salvarLoginNoArquivo(nomeJogador.trim());
                    }

                    // Espera 2 segundos e vai para o /game/index.html usando o IP do serv.txt
                    new Handler(Looper.getMainLooper()).postDelayed(() -> {
                        webView.loadUrl(serverBaseUrl + "/game/index.html");
                    }, 2000);
                } else {
                    // Se o nome salvo no arquivo não estiver mais na lista do servidor, apaga o arquivo antigo
                    if (veioDoArquivo) {
                        File diretorio = getExternalFilesDir(null);
                        if (diretorio != null) {
                            File arquivo = new File(diretorio, "login.txt");
                            if (arquivo.exists()) arquivo.delete();
                        }
                    }
                    // Vai para a tela de erro
                    webView.loadUrl("file:///android_asset/error.html");
                }
            });
        });
    }
}