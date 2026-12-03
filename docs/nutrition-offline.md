# Recomp Nutrition — primera entrega

- Los registros nuevos permiten carbohidratos, grasas y fibra opcionales. Room migra de 2 a 3 sin borrar datos; los valores históricos desconocidos quedan nulos.
- El catálogo se empaqueta como TSV UTF-8 de solo lectura y se procesa localmente. No necesita conexión ni clave API en el teléfono. Conserva el identificador FDC y el nombre original; las palabras en español son alias de búsqueda parciales, no traducciones completas.
- El registro manual sigue disponible sin catálogo. Al editar manualmente un registro USDA se pierde su referencia para no atribuir valores modificados a USDA.
- El respaldo JSON v2 exporta los campos nuevos. La importación/restauración aún no está implementada.
- El generador descarga SR Legacy durante CI (la descarga no ocurre en la app). Para preparar un build local, descarga el CSV ZIP desde https://fdc.nal.usda.gov/download-datasets/ y ejecuta:
  `python3 tools/build_usda_catalog.py archivo.zip --output app/src/main/assets/usda_foods.tsv`
- Pruebas: `python3 -m unittest discover -s tools -p 'test_*.py' -v` y `gradle :app:testDebugUnitTest :app:assembleDebug`.
- Fuente: U.S. Department of Agriculture, Agricultural Research Service, FoodData Central (SR Legacy, abril 2018), https://fdc.nal.usda.gov/. No se sustituyen valores faltantes por cero. El generador excluye alimentos que carecen de energía kcal o proteína y rechaza valores conflictivos.
- Pendientes: validar archivo USDA real en CI, pruebas Android de migración, rendimiento en dispositivo, alias en español completos, Foundation Foods/FNDDS, recetas, metas personalizadas e importación JSON. No publicar como v0.3.0 estable todavía.
