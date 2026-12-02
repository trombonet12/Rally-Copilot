package app.trombito.rallycopilot.motor.comunidad

/**
 * Vectores fijos del contrato v1 de grupos, generados una vez con Python (`cryptography`, `hashlib`, `hmac`), es decir,
 * con una implementación independiente de la del motor. Las firmas ECDSA no son deterministas: la firma de aquí es una
 * de las válidas, y el motor debe aceptarla.
 */
internal object Vectores {
    const val GRUPO = "0123456789abcdef"

    /** Clave del grupo: los bytes 0..31. */
    val CLAVE_GRUPO = ByteArray(32) { it.toByte() }
    const val CLAVE_GRUPO_B64U = "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8"

    /** Nonce fijo del mensaje de ejemplo: A0..AB. */
    val NONCE = ByteArray(12) { (0xA0 + it).toByte() }
    const val CLAVE_DERIVADA_HEX = "f4745bc0b986e1afef75eff96f4b79a33167ecffc67187548d292e1624422d38"
    const val AUTOR_ESPERADO = "9fee03781f3d677a"
    const val COLOR = 4293212469L // 0xFFE53935, el rojo de la paleta
    const val INVITACION =
        "rc1.eyJ2IjoxLCJncnVwbyI6IjAxMjM0NTY3ODlhYmNkZWYiLCJub21icmUiOiJTZXJyYSBkJ0FsZsOgYmlhIiwiY2" +
            "xhdmUiOiJBQUVDQXdRRkJnY0lDUW9MREEwT0R4QVJFaE1VRlJZWEdCa2FHeHdkSGg4In0"
    const val SPKI =
        "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAErpEQA5RwqahN8tjeeN6XVpAR-mpoSiWABmMAge371NvMU7o2n_FYPx" +
            "_SfkRQqwMT2Xzinx6Yq-lif5z5MIIjIA"
    const val PKCS8 =
        "MIGHAgEAMBMGByqGSM49AgEGCCqGSM49AwEHBG0wawIBAQQg6zh-ZIhbgNwlUtZLWgFowpL4L6dSXZIAEnLt5XVfwd" +
            "uhRANCAASukRADlHCpqE3y2N543pdWkBH6amhKJYAGYwCB7fvU28xTujaf8Vg_H9J-RFCrAxPZfOKfHpir6WJ_nPkw" +
            "giMg"
    const val CUERPO =
        "{\"v\":1,\"celda\":\"es.07.ma-10.c.012\",\"huella\":\"a1b2c3d4\",\"dia\":\"2026-12-02\",\"" +
            "totalMs\":7400,\"marcas\":[[0,0],[50,2900],[100,5700],[130,7400]],\"autor\":\"9fee03781f3d" +
            "677a\",\"seudonimo\":\"Joan\",\"color\":4293212469}"
    const val FIRMA =
        "MEUCIQCJzVgKPfADw9P8qi4tiFKbon6IQfe-9DobZtx9p-cpgwIgDWftmkbLHTx0W9hRX90yUOmflq-q-hlUv2-3Bh" +
            "E-1zI"
    const val PASADA_FIRMADA =
        "{\"cuerpo\":{\"v\":1,\"celda\":\"es.07.ma-10.c.012\",\"huella\":\"a1b2c3d4\",\"dia\":\"202" +
            "6-12-02\",\"totalMs\":7400,\"marcas\":[[0,0],[50,2900],[100,5700],[130,7400]],\"autor\":\"" +
            "9fee03781f3d677a\",\"seudonimo\":\"Joan\",\"color\":4293212469},\"clave\":\"MFkwEwYHKoZIzj" +
            "0CAQYIKoZIzj0DAQcDQgAErpEQA5RwqahN8tjeeN6XVpAR-mpoSiWABmMAge371NvMU7o2n_FYPx_SfkRQqwMT2Xzi" +
            "nx6Yq-lif5z5MIIjIA\",\"firma\":\"MEUCIQCJzVgKPfADw9P8qi4tiFKbon6IQfe-9DobZtx9p-cpgwIgDWftm" +
            "kbLHTx0W9hRX90yUOmflq-q-hlUv2-3BhE-1zI\"}"
    const val MIEMBRO_FIRMADO =
        "{\"cuerpo\":{\"v\":1,\"autor\":\"9fee03781f3d677a\",\"clave\":\"MFkwEwYHKoZIzj0CAQYIKoZIzj" +
            "0DAQcDQgAErpEQA5RwqahN8tjeeN6XVpAR-mpoSiWABmMAge371NvMU7o2n_FYPx_SfkRQqwMT2Xzinx6Yq-lif5z5" +
            "MIIjIA\",\"seudonimo\":\"Joan\",\"color\":4293212469},\"clave\":\"MFkwEwYHKoZIzj0CAQYIKoZI" +
            "zj0DAQcDQgAErpEQA5RwqahN8tjeeN6XVpAR-mpoSiWABmMAge371NvMU7o2n_FYPx_SfkRQqwMT2Xzinx6Yq-lif5" +
            "z5MIIjIA\",\"firma\":\"MEUCIFF3v0CgFYkncnxl-zMBFqxmpnoqzzGJWR4F-3-Nxe0hAiEAtvfbGsHeOFZd0BT" +
            "dMsYAzfTL4A1jdxel4Zzd4OQDeQo\"}"
    const val MENSAJE_PASADA =
        "oKGio6SlpqeoqaqrZjVXPJkYnJ6rwkEkkkljrFzL755oyYICyiBpdtTuIDC6y-lntcg_SSqHDxDFJMf0smp_cohLru" +
            "TjJ2s6ECCZ3FsGY2cCZPAa7FL229Kyv4W-BcDCKEricBvE6oekI6MgB3mQhd6sighFXm9TcFbr5FeDbU4TfmLzVebt" +
            "bJuuFRBtxpE9PXotsASpYN-GlXzLvDHwiUxhTFwHkuulKO2GMwUUbu5otKIWF5KerMbjrQvIIjw3FrBTPhRh63yndk" +
            "fBAmlW_DwepUmTgUMg29Gklq7LFD0uvWU1PTmtCxJL5OLwOe6PeAKZ9c7NgsoUbCIwlgHdcRuPdeLPHjlMwDRkr-eV" +
            "oxxg_jVgof50fmUQtT1OzHGIgm8WJ-QMBEpvuOBx5kMjb_wp525JuKQgHntz-LBrpDWe3DEkXDu6a-83yW65dzCkOd" +
            "Tpc7arcglx0-xCXmCx4GUEDhkDx_TI9taYOWNkLuQ1bNurdU8MPq621C2WKqi1Lp2SPyEUbvfYOAHaXsHBxpMWORYo" +
            "-vVtqyKQDavfGr7N5o8xf0nSGNm0cGDNlRM5FM4OvjhF5B09aZRpeBBcviITyZqtRFxUxiC67aQcT7-b5VCo1YKnZH" +
            "_jWA1C67-RiKj4LTP97ikDbys7gUE4ZPjYI2786uO8BtTPK-cU1Q"

    /** El firmante de los vectores (clave fija). */
    fun firmante(): FirmanteSoftware =
        FirmanteSoftware.deClaves(Base64Url.decodificar(SPKI), Base64Url.decodificar(PKCS8))

    val SPKI_BYTES: ByteArray get() = Base64Url.decodificar(SPKI)
}
