#!/bin/sh
# Copia la base al arrancar y cada 24 horas en /respaldos. Conserva 14 días.
# shortcut: quedan en el mismo servidor; para sobrevivir a la pérdida del disco, copiar la carpeta a otro lugar.
set -eu
while true; do
  archivo=/respaldos/flotas-$(date +%Y%m%d-%H%M%S).dump
  # Con nombre provisional: una copia a medias nunca parece válida.
  if pg_dump -Fc -f "$archivo.parcial" && mv "$archivo.parcial" "$archivo"; then
    echo "Copia lista: $archivo"
    # Solo tras una copia buena: si fallan durante semanas, las últimas no se borran.
    find /respaldos -name 'flotas-*.dump' -mtime +14 -delete
    sleep 86400
  else
    rm -f "$archivo.parcial"
    echo "Falló la copia; reintenta en 5 minutos" >&2
    sleep 300
  fi
done
