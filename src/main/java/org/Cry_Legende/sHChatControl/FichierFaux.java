package org.Cry_Legende.sHChatControl;

/** Un fichier de réglages qui ne peut pas être appliqué : son nom, et ce qui ne va pas. */
final class FichierFaux extends IllegalArgumentException {

    final String fichier;

    FichierFaux(String fichier, String erreur) {
        super(erreur);
        this.fichier = fichier;
    }
}
