package com.luminalis.service;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

/** E-posta gönderimi. MAIL_HOST tanımlı değilse kapalıdır ve ekranlarda "Şifremi unuttum" görünmez. */
@Service
public class EpostaServis {

    private final ObjectProvider<JavaMailSender> gonderici;
    private final String sunucu;
    private final String gonderen;

    public EpostaServis(
            ObjectProvider<JavaMailSender> gonderici,
            @Value("${spring.mail.host:}") String sunucu,
            @Value("${luminalis.mail.from:}") String gonderen
    ) {
        this.gonderici = gonderici;
        this.sunucu = sunucu;
        this.gonderen = gonderen;
    }

    public boolean acik() {
        return !sunucu.isBlank() && !gonderen.isBlank();
    }

    public void gonder(String kime, String konu, String metin) {
        SimpleMailMessage posta = new SimpleMailMessage();
        posta.setFrom("Luminalis <" + gonderen + ">");
        posta.setTo(kime);
        posta.setSubject(konu);
        posta.setText(metin);
        gonderici.getObject().send(posta);
    }
}
