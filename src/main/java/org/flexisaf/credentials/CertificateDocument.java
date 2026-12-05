package org.flexisaf.credentials;

import java.awt.image.BufferedImage;
import java.io.*;
import java.util.Map;
import com.google.zxing.*;
import com.google.zxing.qrcode.QRCodeWriter;
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.springframework.http.HttpStatus;

/** Renders a holder-approved, printable award with a QR pointing to its live share. */
final class CertificateDocument {
    static byte[] render(Map<String,String> award,CampusShares.Created share,String institutionName) {
        try (var doc=new PDDocument();var output=new ByteArrayOutputStream();
             var fontSource=CertificateDocument.class.getResourceAsStream("/org/apache/pdfbox/resources/ttf/LiberationSans-Regular.ttf")) {
            var page=new PDPage(PDRectangle.A4);
            doc.addPage(page);
            var font=PDType0Font.load(doc,fontSource);
            var qr=new QRCodeWriter().encode(share.verificationUrl(),BarcodeFormat.QR_CODE,256,256);
            var image=new BufferedImage(256,256,BufferedImage.TYPE_INT_RGB);
            for(int y=0;y<256;y++) for(int x=0;x<256;x++) image.setRGB(x,y,qr.get(x,y)?0:0xffffff);
            try(var canvas=new PDPageContentStream(doc,page)) {
                line(canvas,font,institutionName,29,748);
                line(canvas,font,"Academic certificate",22,695);
                line(canvas,font,award.get("studentName"),32,590);
                line(canvas,font,award.get("degreeLevel")+" · "+award.get("fieldOfStudy"),22,540);
                line(canvas,font,"Award date  "+award.get("awardDate"),14,496);
                canvas.drawImage(LosslessFactory.createFromImage(doc,image),50,208,180,180);
                line(canvas,font,"Scan to check the current status and authorized details.",12,175);
                line(canvas,font,share.serial(),13,137);
                line(canvas,font,"SHA-256 of signed claims",10,100);
                line(canvas,font,CampusTokens.digest(new String(CampusSignatures.canonical(award),java.nio.charset.StandardCharsets.UTF_8)),10,80);
            }
            doc.save(output);
            return output.toByteArray();
        } catch (IllegalArgumentException unsupportedGlyph) {
            throw new CredentialFailure(HttpStatus.UNPROCESSABLE_ENTITY,"certificate_text_unsupported");
        } catch (IOException | WriterException failure) {throw new IllegalStateException("Certificate rendering unavailable",failure);}
    }
    private static void line(PDPageContentStream canvas,PDType0Font font,String text,float size,float y) throws IOException {
        float width=font.getStringWidth(text)/1000f;
        float fit=width==0?size:Math.min(size,490/width);
        canvas.beginText(); canvas.setFont(font,fit); canvas.newLineAtOffset(52,y); canvas.showText(text);canvas.endText();
    }
}
