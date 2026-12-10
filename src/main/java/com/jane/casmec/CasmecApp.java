package com.jane.casmec;

import com.jane.casmec.api.CasmecApiServer;
import com.jane.casmec.service.CasmecService;
import com.jane.casmec.ui.LoginFrame;
import com.jane.casmec.ui.Theme;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class CasmecApp {
    private static final Logger LOGGER = Logger.getLogger(CasmecApp.class.getName());

    private CasmecApp() {
    }

    public static void main(String[] args) throws Exception {
        CasmecService service = new CasmecService();
        int apiPort = Integer.parseInt(System.getenv().getOrDefault("CASMEC_API_PORT", "8787"));
        CasmecApiServer apiServer = new CasmecApiServer(service, apiPort);
        apiServer.start();
        Runtime.getRuntime().addShutdownHook(new Thread(apiServer::stop, "casmec-api-shutdown"));

        if (Arrays.asList(args).contains("--api-only")) {
            new CountDownLatch(1).await();
            return;
        }

        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (ReflectiveOperationException | javax.swing.UnsupportedLookAndFeelException exception) {
                LOGGER.log(Level.WARNING, "Could not apply the operating-system look and feel.", exception);
            }
            Theme.install();
            new LoginFrame(service).setVisible(true);
        });
    }
}
