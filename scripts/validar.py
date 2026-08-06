#!/usr/bin/env python3
"""Valida la coherencia interna del proyecto.

    python3 scripts/validar.py

Comprueba:
  1. Que todos los .json del repositorio estén bien formados.
  2. Que la tarjeta adaptable sea válida (versión, ids únicos, botón de envío).
  3. Que cada expresión outputs('X') / body('X') de los flujos apunte a una acción
     que existe en ese mismo flujo.
  4. Que cada runAfter apunte a una acción hermana existente.
  5. Que los flujos tengan condiciones de desencadenador y control de simultaneidad.
  6. Que los campos que leen los flujos coincidan con los ids de la tarjeta.
  7. Que las claves de configuración que usan los flujos existan en el ejemplo.

No valida contra Power Automate: los nombres internos de las operaciones de conector
solo se pueden confirmar en un tenant real.
"""

import json
import re
import sys
from pathlib import Path

RAIZ = Path(__file__).resolve().parent.parent

errores: list[str] = []
avisos: list[str] = []


def error(msg: str) -> None:
    errores.append(msg)


def aviso(msg: str) -> None:
    avisos.append(msg)


# --------------------------------------------------------------------------- 1
def cargar_json(ruta: Path):
    try:
        return json.loads(ruta.read_text(encoding="utf-8"))
    except json.JSONDecodeError as exc:
        error(f"{ruta.relative_to(RAIZ)}: JSON inválido - {exc}")
        return None


def json_bien_formados() -> dict[Path, object]:
    cargados = {}
    for ruta in sorted(RAIZ.rglob("*.json")):
        if "dist" in ruta.parts or ".git" in ruta.parts:
            continue
        datos = cargar_json(ruta)
        if datos is not None:
            cargados[ruta] = datos
    return cargados


# --------------------------------------------------------------------------- 2
def validar_tarjeta(ruta: Path, tarjeta: dict) -> set[str]:
    """Devuelve los ids de los campos de entrada de la tarjeta."""
    nombre = ruta.relative_to(RAIZ)
    if tarjeta.get("type") != "AdaptiveCard":
        error(f"{nombre}: falta 'type': 'AdaptiveCard'")
        return set()
    if "version" not in tarjeta:
        error(f"{nombre}: falta 'version'")

    ids: list[str] = []

    def recorrer(nodo):
        if isinstance(nodo, dict):
            if str(nodo.get("type", "")).startswith("Input."):
                if "id" not in nodo:
                    error(f"{nombre}: hay un {nodo.get('type')} sin 'id'")
                else:
                    ids.append(nodo["id"])
                if nodo.get("isRequired") and not nodo.get("errorMessage"):
                    aviso(
                        f"{nombre}: el campo '{nodo.get('id')}' es obligatorio pero no "
                        f"tiene 'errorMessage'; Teams muestra un texto genérico"
                    )
            for valor in nodo.values():
                recorrer(valor)
        elif isinstance(nodo, list):
            for valor in nodo:
                recorrer(valor)

    recorrer(tarjeta.get("body", []))

    duplicados = {i for i in ids if ids.count(i) > 1}
    if duplicados:
        error(f"{nombre}: ids de entrada duplicados: {', '.join(sorted(duplicados))}")

    acciones = tarjeta.get("actions", [])
    if not any(a.get("type") == "Action.Submit" for a in acciones):
        error(
            f"{nombre}: no tiene ningún Action.Submit. Sin botón de envío, la acción "
            f"'esperar una respuesta' nunca continúa."
        )
    return set(ids)


# --------------------------------------------------------------------------- 3-5
REF_ACCION = re.compile(r"(?:outputs|body|actions|result)\('([^']+)'\)")


def acciones_del_flujo(acciones: dict, acumulado: dict[str, list[str]], padre: str = "") -> None:
    """Registra todos los nombres de acción y sus hermanas, recursivamente."""
    hermanas = list(acciones.keys())
    for nombre, accion in acciones.items():
        acumulado[nombre] = hermanas
        if not isinstance(accion, dict):
            continue
        for clave in ("actions", "else"):
            sub = accion.get(clave)
            if isinstance(sub, dict):
                sub = sub.get("actions", sub) if clave == "else" else sub
                if isinstance(sub, dict):
                    acciones_del_flujo(sub, acumulado, nombre)


def validar_flujo(ruta: Path, flujo: dict) -> set[str]:
    """Devuelve los campos del formulario que el flujo referencia."""
    nombre = ruta.relative_to(RAIZ)

    triggers = flujo.get("triggers", {})
    if not triggers:
        error(f"{nombre}: no tiene disparador")
        return set()

    for tnombre, trigger in triggers.items():
        if not trigger.get("conditions"):
            error(
                f"{nombre}: el disparador '{tnombre}' no tiene condiciones. "
                f"Sin ellas el bot se responde a sí mismo en bucle."
            )
        else:
            textos = " ".join(c.get("expression", "") for c in trigger["conditions"])
            if "<!-- BIC -->" not in textos:
                error(
                    f"{nombre}: ninguna condición del disparador filtra por el marcador "
                    f"'<!-- BIC -->' (protección anti-bucle)"
                )
        simultaneidad = (
            trigger.get("runtimeConfiguration", {}).get("concurrency", {}).get("runs")
        )
        if not simultaneidad:
            aviso(
                f"{nombre}: el disparador no tiene control de simultaneidad; los "
                f"reportes se procesan de a uno"
            )

    acciones: dict[str, list[str]] = {}
    acciones_del_flujo(flujo.get("actions", {}), acciones)
    conocidas = set(acciones)

    texto = json.dumps(flujo, ensure_ascii=False)
    for referencia in sorted(set(REF_ACCION.findall(texto))):
        if referencia not in conocidas:
            error(
                f"{nombre}: se referencia la acción '{referencia}', que no existe en "
                f"este flujo"
            )

    def revisar_run_after(acciones_dict: dict) -> None:
        hermanas = set(acciones_dict)
        for nombre_accion, accion in acciones_dict.items():
            if not isinstance(accion, dict):
                continue
            for previa in (accion.get("runAfter") or {}):
                if previa not in hermanas:
                    error(
                        f"{nombre}: '{nombre_accion}' tiene runAfter sobre '{previa}', "
                        f"que no es una acción hermana"
                    )
            for clave in ("actions",):
                if isinstance(accion.get(clave), dict):
                    revisar_run_after(accion[clave])
            rama_else = accion.get("else")
            if isinstance(rama_else, dict) and isinstance(rama_else.get("actions"), dict):
                revisar_run_after(rama_else["actions"])

    revisar_run_after(flujo.get("actions", {}))

    campos = set(re.findall(r"Datos_del_formulario'\)\?\['([^']+)'\]", texto))
    return campos


# --------------------------------------------------------------------------- 7
def validar_configuracion(flujos: dict[Path, dict], ejemplo: dict) -> None:
    usadas = set()
    for flujo in flujos.values():
        texto = json.dumps(flujo, ensure_ascii=False)
        for grupo, clave in re.findall(
            r"Configuracion'\)\['([^']+)'\]\['([^']+)'\]", texto
        ):
            usadas.add((grupo, clave))

    for grupo, clave in sorted(usadas):
        if grupo not in ejemplo:
            error(f"config/configuracion.ejemplo.json: falta el grupo '{grupo}'")
        elif clave not in ejemplo[grupo]:
            error(
                f"config/configuracion.ejemplo.json: falta '{grupo}.{clave}', que los "
                f"flujos sí usan"
            )


# --------------------------------------------------------------------------- main
def main() -> int:
    print("Validando el proyecto...\n")

    cargados = json_bien_formados()
    print(f"  {len(cargados)} archivos JSON leídos")

    ruta_tarjeta = RAIZ / "cards" / "01-formulario-reporte.json"
    campos_tarjeta: set[str] = set()
    if ruta_tarjeta in cargados:
        campos_tarjeta = validar_tarjeta(ruta_tarjeta, cargados[ruta_tarjeta])
        print(f"  tarjeta: campos {sorted(campos_tarjeta)}")

    flujos = {r: d for r, d in cargados.items() if r.parent.name == "flows"}
    campos_usados: set[str] = set()
    for ruta, flujo in flujos.items():
        campos_usados |= validar_flujo(ruta, flujo)
        print(f"  flujo: {ruta.name}")

    faltantes = campos_usados - campos_tarjeta
    if faltantes:
        error(
            f"los flujos leen campos que la tarjeta no define: "
            f"{', '.join(sorted(faltantes))}"
        )
    sin_usar = campos_tarjeta - campos_usados
    if sin_usar:
        aviso(f"campos de la tarjeta que ningún flujo lee: {', '.join(sorted(sin_usar))}")

    ruta_config = RAIZ / "config" / "configuracion.ejemplo.json"
    if ruta_config in cargados:
        validar_configuracion(flujos, cargados[ruta_config])

    print()
    for msg in avisos:
        print(f"  AVISO  {msg}")
    for msg in errores:
        print(f"  ERROR  {msg}")

    if errores:
        print(f"\n{len(errores)} error(es), {len(avisos)} aviso(s).")
        return 1
    print(f"\nTodo bien. {len(avisos)} aviso(s).")
    return 0


if __name__ == "__main__":
    sys.exit(main())
