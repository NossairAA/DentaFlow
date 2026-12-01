package fr.dentaflow.identite.infrastructure;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;

/**
 * QR code de l'enrôlement TOTP, en SVG, renvoyé en URI {@code data:} : la CSP autorise déjà les
 * images {@code data:} et aucun script tiers n'est nécessaire dans le navigateur (ADR-0014).
 */
public final class GenerateurQrCode {

    private static final int MARGE = 4;

    private GenerateurQrCode() {}

    /** URI {@code data:image/svg+xml;base64,…} du QR code du texte donné. */
    public static String enUriData(String texte) {
        BitMatrix matrice;
        try {
            matrice = new QRCodeWriter()
                    .encode(
                            texte,
                            BarcodeFormat.QR_CODE,
                            0,
                            0,
                            Map.of(
                                    EncodeHintType.ERROR_CORRECTION,
                                    ErrorCorrectionLevel.M,
                                    EncodeHintType.MARGIN,
                                    MARGE,
                                    EncodeHintType.CHARACTER_SET,
                                    StandardCharsets.UTF_8.name()));
        } catch (WriterException erreur) {
            throw new IllegalStateException("QR code impossible à produire", erreur);
        }
        String svg = svg(matrice);
        return "data:image/svg+xml;base64," + Base64.getEncoder().encodeToString(svg.getBytes(StandardCharsets.UTF_8));
    }

    static String svg(BitMatrix matrice) {
        int largeur = matrice.getWidth();
        int hauteur = matrice.getHeight();
        StringBuilder chemin = new StringBuilder();
        for (int y = 0; y < hauteur; y++) {
            for (int x = 0; x < largeur; x++) {
                if (matrice.get(x, y)) {
                    chemin.append('M').append(x).append(' ').append(y).append("h1v1h-1z");
                }
            }
        }
        return "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 %d %d\" shape-rendering=\"crispEdges\">"
                        .formatted(largeur, hauteur)
                + "<rect width=\"100%\" height=\"100%\" fill=\"#fff\"/>"
                + "<path fill=\"#000\" d=\"" + chemin + "\"/></svg>";
    }
}
