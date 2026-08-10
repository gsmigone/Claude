#!/usr/bin/env python3
"""Arma el paquete de importación (formato heredado) de la variante solo-teams.

Ese formato es el que acepta Power Automate en
  Mis flujos > Importar > Paquete de importación (heredado)
y NO requiere Dataverse ni soluciones.

Uso:

    # Con los IDs reales (recomendado: el flujo queda casi listo)
    python3 scripts/build_paquete_teams.py \\
        --equipo a1b2c3d4-1111-2222-3333-444455556666 \\
        --canal '19:abcdef0123456789@thread.tacv2'

    # Sin IDs: quedan los marcadores de posición y se eligen en el diseñador
    python3 scripts/build_paquete_teams.py

Genera dist/BotIncidentesTeams.zip.

El script también incrusta las tarjetas adaptables de solo-teams/cards/ dentro de las
acciones que las usan, así no hay que pegarlas a mano después de importar.

Leer solo-teams/README.md: la importación no pudo probarse contra un tenant real, así
que la guía manual (solo-teams/GUIA-PASO-A-PASO.md) es el camino garantizado.
"""

import argparse
import json
import uuid
import zipfile
from datetime import datetime, timezone
from pathlib import Path

RAIZ = Path(__file__).resolve().parent.parent
BASE = RAIZ / "solo-teams"
DESTINO = RAIZ / "dist"
NOMBRE_ZIP = "BotIncidentesTeams.zip"

PLACEHOLDER_EQUIPO = "<GUID_DEL_EQUIPO>"
PLACEHOLDER_CANAL = "19:xxxxxxxx@thread.tacv2"

ICONO_TEAMS = (
    "https://connectoricons-prod.azureedge.net/releases/v1.0.1663/1.0.1663.3402/teams/icon.png"
)

# GUID fijos para que reimportar actualice el mismo flujo en vez de duplicarlo.
FLUJOS = [
    {
        "archivo": "A1-pedir-captura.json",
        "nombre": "Bot incidentes - A1 Pedir captura",
        "id": "df81933e-a925-4503-add6-3c0df37dfdb2",
        "recurso": "d5c7cfd9-a3a3-4af6-b4d6-5504781074d9",
    },
    {
        "archivo": "A2-reporte-y-aviso.json",
        "nombre": "Bot incidentes - A2 Reporte y aviso",
        "id": "742cf95e-41d1-4a97-a574-de0ab85c107e",
        "recurso": "07bfe487-0362-474c-bbe4-e7d4800ab484",
    },
]

RECURSO_TEAMS = "752bfe68-8d7e-45ee-ab38-64e856dc81ed"

# Marcador de posición dentro de la definición -> tarjeta que lo reemplaza.
TARJETAS = {
    "01-formulario-reporte.json": "cards/01-formulario-reporte.json",
    "02-aviso-nuevo-incidente.json": "cards/02-aviso-nuevo-incidente.json",
}


def incrustar_tarjetas(nodo, cargadas: dict[str, str]) -> int:
    """Reemplaza los '<<< PEGAR AQUI EL JSON DE ... >>>' por el contenido real."""
    reemplazos = 0
    if isinstance(nodo, dict):
        for clave, valor in list(nodo.items()):
            if isinstance(valor, str) and valor.startswith("<<<"):
                for archivo, contenido in cargadas.items():
                    if archivo in valor:
                        nodo[clave] = contenido
                        reemplazos += 1
                        break
            else:
                reemplazos += incrustar_tarjetas(valor, cargadas)
    elif isinstance(nodo, list):
        for valor in nodo:
            reemplazos += incrustar_tarjetas(valor, cargadas)
    return reemplazos


def sustituir_ids(nodo, equipo: str | None, canal: str | None) -> int:
    cambios = 0
    if isinstance(nodo, dict):
        for clave, valor in list(nodo.items()):
            if isinstance(valor, str):
                nuevo = valor
                if equipo:
                    nuevo = nuevo.replace(PLACEHOLDER_EQUIPO, equipo)
                if canal:
                    nuevo = nuevo.replace(PLACEHOLDER_CANAL, canal)
                if nuevo != valor:
                    nodo[clave] = nuevo
                    cambios += 1
            else:
                cambios += sustituir_ids(valor, equipo, canal)
    elif isinstance(nodo, list):
        for valor in nodo:
            cambios += sustituir_ids(valor, equipo, canal)
    return cambios


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--equipo", help="GUID del equipo de Teams")
    parser.add_argument("--canal", help="ID del canal (19:...@thread.tacv2)")
    args = parser.parse_args()

    cargadas = {
        nombre: json.dumps(
            json.loads((BASE / ruta).read_text(encoding="utf-8")),
            ensure_ascii=False,
            indent=2,
        )
        for nombre, ruta in TARJETAS.items()
    }

    creado = datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%S.0000000Z")
    recursos: dict[str, dict] = {
        RECURSO_TEAMS: {
            "id": "/providers/Microsoft.PowerApps/apis/shared_teams",
            "name": "shared_teams",
            "type": "Microsoft.PowerApps/apis",
            "details": {
                "displayName": "Microsoft Teams",
                "iconUri": ICONO_TEAMS,
                "environmentName": "",
                "sharedType": "NotShared",
            },
            "configurableBy": "System",
            "hierarchy": "Child",
            "dependsOn": [],
        }
    }

    archivos: dict[str, str] = {}

    for flujo in FLUJOS:
        definicion = json.loads((BASE / "flows" / flujo["archivo"]).read_text("utf-8"))

        incrustadas = incrustar_tarjetas(definicion, cargadas)
        cambios = sustituir_ids(definicion, args.equipo, args.canal)
        print(f"- {flujo['archivo']}: {incrustadas} tarjeta(s), {cambios} id(s)")

        recursos[flujo["recurso"]] = {
            "id": f"/providers/Microsoft.Flow/flows/{flujo['id']}",
            "name": flujo["id"],
            "type": "Microsoft.Flow/flows",
            "suggestedCreationType": "New",
            "creationType": "New, Existing, Update",
            "details": {"displayName": flujo["nombre"], "sharedType": "NotShared"},
            "configurableBy": "User",
            "hierarchy": "Root",
            "dependsOn": [RECURSO_TEAMS],
        }

        carpeta = f"Microsoft.Flow/flows/{flujo['id']}"
        archivos[f"{carpeta}/definition.json"] = json.dumps(
            {
                "name": flujo["id"],
                "id": f"/providers/Microsoft.Flow/flows/{flujo['id']}",
                "type": "Microsoft.Flow/flows",
                "properties": {
                    "apiId": "/providers/Microsoft.PowerApps/apis/shared_logicflows",
                    "displayName": flujo["nombre"],
                    "definition": definicion,
                    "connectionReferences": {
                        "shared_teams": {
                            "connectionName": f"shared-teams-{uuid.uuid4()}",
                            "source": "Embedded",
                            "id": "/providers/Microsoft.PowerApps/apis/shared_teams",
                            "tier": "NotSpecified",
                        }
                    },
                    "flowFailureAlertSubscribed": False,
                },
            },
            ensure_ascii=False,
            indent=2,
        )
        archivos[f"{carpeta}/apisMap.json"] = json.dumps(
            {"shared_teams": RECURSO_TEAMS}, indent=2
        )

    archivos["manifest.json"] = json.dumps(
        {
            "schema": "1.0",
            "details": {
                "displayName": "Bot de incidentes para Teams",
                "description": (
                    "Recibe reportes de incidentes en un canal de Teams, pide título, "
                    "descripción y captura de pantalla, y publica el aviso en el canal."
                ),
                "createdTime": creado,
                "packageTelemetryId": str(uuid.uuid4()),
                "creator": "",
                "sourceEnvironment": "",
            },
            "resources": recursos,
        },
        ensure_ascii=False,
        indent=2,
    )

    DESTINO.mkdir(exist_ok=True)
    salida = DESTINO / NOMBRE_ZIP
    with zipfile.ZipFile(salida, "w", zipfile.ZIP_DEFLATED) as zf:
        for ruta, contenido in archivos.items():
            zf.writestr(ruta, contenido)

    print(f"\nPaquete generado: {salida.relative_to(RAIZ)}")
    if not (args.equipo and args.canal):
        print(
            "Aviso: se generó sin --equipo/--canal, así que el disparador y las acciones\n"
            "de Teams quedan con marcadores de posición. Después de importar hay que\n"
            "elegir el equipo y el canal en cada acción."
        )
    print("Importar en: make.powerautomate.com > Mis flujos > Importar >")
    print("             Paquete de importación (heredado)")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
