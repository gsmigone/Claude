#!/usr/bin/env python3
"""Empaqueta los flujos de flows/ en una solución no administrada de Power Platform.

    python3 scripts/build_solution.py

Genera dist/BotIncidentesTeamsServiceNow_1_0_0_0.zip, que se importa desde
make.powerautomate.com > Soluciones > Importar solución.

Leer docs/09-importar-solucion.md antes de usarlo: la importación de soluciones
requiere Dataverse en el entorno y no pudo probarse contra un tenant real.
La construcción manual (docs/04 y docs/05) es el camino recomendado.
"""

import json
import shutil
import zipfile
from pathlib import Path

RAIZ = Path(__file__).resolve().parent.parent
ORIGEN = RAIZ / "solution" / "src"
DESTINO = RAIZ / "dist"
NOMBRE = "BotIncidentesTeamsServiceNow_1_0_0_0.zip"

# Cada flujo: archivo de origen -> nombre del archivo dentro de Workflows/.
# Los nombres tienen que coincidir exactamente con los <JsonFileName> de customizations.xml.
FLUJOS = [
    (
        "BIC-01-recepcion-reporte.json",
        "BIC-01Recepciondereporte-0A35F5F8-73B8-4F0C-AA27-1060D9C5D99E.json",
    ),
    (
        "BIC-02-captura-pantalla.json",
        "BIC-02Capturadepantalla-D1CAD00C-0EBD-48AF-8F89-686137076D8C.json",
    ),
]

# Referencias de conexión declaradas en customizations.xml.
# La clave es el connectionName que usan las acciones dentro de la definición.
REFERENCIAS = {
    "shared_teams": "bic_shared_teams",
    "shared_office365users": "bic_shared_office365users",
    "shared_sharepointonline": "bic_shared_sharepointonline",
    "shared_service-now": "bic_shared_servicenow",
}


def referencias_de_conexion(definicion: dict) -> dict:
    """Arma el bloque connectionReferences a partir de las conexiones que usa la definición."""
    usadas = set()

    def recorrer(nodo):
        if isinstance(nodo, dict):
            host = nodo.get("host")
            if isinstance(host, dict) and "connectionName" in host:
                usadas.add(host["connectionName"])
            for valor in nodo.values():
                recorrer(valor)
        elif isinstance(nodo, list):
            for valor in nodo:
                recorrer(valor)

    recorrer(definicion)

    referencias = {}
    for conexion in sorted(usadas):
        logico = REFERENCIAS.get(conexion)
        if logico is None:
            print(
                f"  ! aviso: '{conexion}' no tiene referencia de conexión declarada.\n"
                f"    Es el caso del conector personalizado de adjuntos: hay que\n"
                f"    reconectarlo a mano después de importar la solución."
            )
            continue
        referencias[conexion] = {
            "runtimeSource": "invoker",
            "connection": {"connectionReferenceLogicalName": logico},
            "api": {"name": conexion},
        }
    return referencias


def main() -> int:
    trabajo = DESTINO / "_paquete"
    if trabajo.exists():
        shutil.rmtree(trabajo)
    shutil.copytree(ORIGEN, trabajo)
    (trabajo / "Workflows").mkdir(exist_ok=True)

    for archivo_origen, archivo_destino in FLUJOS:
        ruta = RAIZ / "flows" / archivo_origen
        definicion = json.loads(ruta.read_text(encoding="utf-8"))
        print(f"- {archivo_origen}")

        client_data = {
            "properties": {
                "connectionReferences": referencias_de_conexion(definicion),
                "definition": definicion,
            }
        }
        (trabajo / "Workflows" / archivo_destino).write_text(
            json.dumps(client_data, ensure_ascii=False, indent=2), encoding="utf-8"
        )

    DESTINO.mkdir(exist_ok=True)
    salida = DESTINO / NOMBRE
    with zipfile.ZipFile(salida, "w", zipfile.ZIP_DEFLATED) as zf:
        for ruta in sorted(trabajo.rglob("*")):
            if ruta.is_file():
                zf.write(ruta, ruta.relative_to(trabajo).as_posix())

    shutil.rmtree(trabajo)
    print(f"\nSolución generada: {salida.relative_to(RAIZ)}")
    print("Importar desde make.powerautomate.com > Soluciones > Importar solución.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
