# bubbleSpeed

App Android con dos burbujas flotantes sobre cualquier app: tu velocidad por GPS y el límite de la vía. Sin librerías externas; el APK pesa unos 37 KB.

[⬇ Descargar APK](https://github.com/yagoEstudios/bubbleSpeed/releases)

## Uso

1. Abre **bubbleSpeed**, pulsa **Iniciar** y da los permisos: ubicación precisa y mostrar sobre otras apps.
2. Ajusta el tamaño de cada burbuja y la disposición, y arrástralas a su sitio. Con **Mover burbujas** en OFF se quedan fijas.
3. El icono **Waze + bubbleSpeed** abre Waze con las burbujas. fastMaps también lo hace al elegir Waze.

Para quitarlas: **Parar** en la notificación o en la app.

## Límites de velocidad

Salen de [OpenStreetMap](https://www.openstreetmap.org/copyright) (© colaboradores de OpenStreetMap) a través de la API pública Overpass, a la que se envían las coordenadas para descargar las vías cercanas. Si una vía no tiene límite puesto, su burbuja no se muestra.

## Compilar

```bash
./gradlew assembleRelease
```

Requiere Android 8 o superior.
