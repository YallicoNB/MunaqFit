param([string]$Api = 'http://localhost:8080')
$ErrorActionPreference = 'Stop'
$documento = Invoke-RestMethod "$Api/v3/api-docs"
$rutas = @{}
foreach ($ruta in $documento.paths.PSObject.Properties) {
    if ($ruta.Name -match '^/api/(public/(tienda|pagos)/|cliente/|auth/(cliente/|logout|refresh)|empleado/(preparacion|ventas/efectivo)|admin/configuracion/preparacion|mercadopago/)') {
        foreach($operacion in $ruta.Value.PSObject.Properties) {
            if($operacion.Name -notin @('get','post','put','patch','delete')){continue}
            $publica=$ruta.Name -match '^/api/(public/|auth/|mercadopago/webhook$)'
            if($publica){$operacion.Value | Add-Member -Force -NotePropertyName security -NotePropertyValue @()}
            $roles=if($ruta.Name -match '^/api/cliente/'){ @('CLIENTE') }
                elseif($ruta.Name -match '^/api/admin/'){ @('ADMIN') }
                elseif(!$publica){ @('ADMIN','EMPLEADO') }else{ @() }
            $operacion.Value | Add-Member -Force -NotePropertyName 'x-roles' -NotePropertyValue $roles
        }
        $rutas[$ruta.Name] = $ruta.Value
    }
}
$documento.paths = $rutas
$esquemas = @{}
$pendientes = [System.Collections.Generic.Queue[string]]::new()
function AgregarReferencias($valor) {
    $texto = $valor | ConvertTo-Json -Depth 100
    foreach($coincidencia in [regex]::Matches($texto,'#/components/schemas/([^"\s]+)')) {
        $pendientes.Enqueue($coincidencia.Groups[1].Value)
    }
}
AgregarReferencias $rutas
while($pendientes.Count -gt 0) {
    $nombre = $pendientes.Dequeue()
    if($esquemas.ContainsKey($nombre)){continue}
    $esquema = $documento.components.schemas.$nombre
    if(!$esquema){throw "Referencia de contrato inexistente: $nombre"}
    $esquemas[$nombre] = $esquema
    AgregarReferencias $esquema
}
$documento.components.schemas = $esquemas
$documento.info.title = 'MunaqFit - bases compartidas del integrante 1'
$documento.info.version = '1.0.0'
$documento.servers = @(@{url='http://localhost:8080';description='Desarrollo local; no contiene credenciales'})
$documento | Add-Member -NotePropertyName 'x-reglas' -NotePropertyValue @{
    pagos='Solo sandbox; no habilitar cobros reales';
    invitado='Nombre y celular peruano obligatorios; correo opcional';
    recojo='Solo se prepara un pedido PAGADO';
    idempotencia='Reutilizar solicitudId y el mismo cuerpo si la respuesta se pierde; 409 exige revisar el conflicto';
    fechas='LocalDateTime sin offset representa America/Lima';
    permisos='SecurityConfig.java es la autoridad de permisos; no asumir acceso publico por el Swagger';
    preparacion='NO_INICIADO -> POR_PREPARAR (al pagar) -> EN_PREPARACION -> LISTO -> ENTREGADO';
    estimado='Instante del pago + minutos guardados en el pedido; no constituye garantia de tiempo'
}
$destino = Join-Path $PSScriptRoot '../contracts/bases.openapi.json'
New-Item -ItemType Directory -Force (Split-Path $destino) | Out-Null
$documento | ConvertTo-Json -Depth 100 | Set-Content -LiteralPath $destino -Encoding utf8
Write-Output 'Contrato exportado sin datos de usuarios, tokens ni claves.'
