# Calculadora 3D — app Android

App nativo (Kotlin + Jetpack Compose + Material 3) criado a partir da planilha
`Calculadora_Custo_Impressao_3D.xlsm`. Sem login e sem loja: instalação direta no celular.

## Instalar no Galaxy S25 Ultra

**Opção A — arquivo (mais simples)**
1. Copie `Calculadora3D.apk` para o celular (OneDrive, Google Drive, cabo USB ou e-mail).
2. Abra o arquivo no app *Meus Arquivos* e toque em **Instalar**.
3. Na primeira vez, o Android pede para **permitir instalar apps desta fonte**: libere só para o app usado para abrir o APK.
4. Se o **Proteção automática / Auto Blocker** do One UI estiver ligado, ele bloqueia apps de fora da loja.
   Desligue temporariamente em *Configurações → Segurança e privacidade → Auto Blocker*, instale e ligue de novo.

**Opção B — cabo USB (adb)**
1. No celular: *Configurações → Sobre o telefone → Informações de software* → toque 7× em **Número de compilação**.
2. *Opções do desenvolvedor* → ligue **Depuração USB**, conecte o cabo e autorize o computador.
3. No PC: `adb install -r Calculadora3D.apk`

Atualizações: instale o novo APK por cima. Os dados ficam, porque o app é sempre assinado com a mesma chave
(`calc3d-release.keystore`, guarde-a com `keystore.properties`; sem ela não dá para atualizar sem desinstalar).

## Compilar
```
set JAVA_HOME=%USERPROFILE%\.jdks\jdk-17.0.21.1+2
gradlew assembleRelease
```
APK em `app/build/outputs/apk/release/app-release.apk`. Testes do motor de cálculo: `gradlew testDebugUnitTest`.

## O que tem
- **Calculadora** abre direto. Plástico (g) e tempo (aceita `2h35`, `2:35`, `2,5`) ficam em destaque,
  e o preço, custo e lucro ficam fixos no rodapé. Energia, potência, falha, amortização e mão de obra ficam recolhidos.
- **Peça única ou bandeja**: na bandeja, o custo é dividido pelas peças e comparado com a peça impressa sozinha
  (economia por peça, % e total do lote).
- **Filamentos**: marca, material, cor, R$/kg e estoque do rolo. *+ Rolo → Importar DANFE* cadastra os rolos da nota
  (XML ou PDF), com frete, impostos e desconto rateados em proporção ao valor de cada item. No cálculo: preço padrão, **média** das cores escolhidas
  ou **gramas por cor**.
- **Importar `.gcode.3mf`** (Bambu Studio/Orca): lê tempo, peso, gramas por cor e miniatura, e associa as cores aos
  filamentos cadastrados. Também abre pelo *Compartilhar* de outro app.
- **Portfólio** em galeria com busca, imagem (MakerWorld, 3MF ou galeria) e link do MakerWorld.
  No app ou site do MakerWorld: *Compartilhar → Calculadora 3D* cria o projeto.
  O **preço praticado** segue o sugerido até você definir outro (lápis no card de preço); um alerta avisa quando o
  filamento encarece e o praticado fica abaixo do sugerido.
  Com um projeto aberto na calculadora, **Trocar cor** usa outra cor do estoque sem mexer no original; ao atualizar, você
  escolhe entre gravar no projeto ou criar uma versão com a tag **Personalizado**. O orçamento avisa o cliente da troca.
  **Registrar impressão** mostra gramas por cor e tempo previstos para você confirmar ou corrigir com o gasto real.
- **Orçamentos** por cliente: vários itens, quantidade, desconto (manual ou automático por quantidade), frete,
  arredondamento, status (rascunho → enviado → aprovado → produzido → entregue). Expectativa de entrega
  opcional. Envio em PDF (documento com fotos e valores) ou WhatsApp (texto do orçamento com as fotos dos itens
  anexadas). Marcar como *Produzido* dá baixa no estoque de filamento.
- **Configurações**: backup no Google Drive com a conta Google do celular, restauração, CSV, importação das 30
  simulações da planilha/Access, padrões de cálculo, acessórios e marketplaces (Shopee e Mercado Livre,
  **desligados por padrão**).

## MakerWorld
O MakerWorld não tem API pública e bloqueia acessos automáticos (Cloudflare). Por isso:
- não dá para sincronizar as **coleções** da sua conta de forma confiável;
- o app abre a página do modelo num navegador interno (WebView) para ler nome e imagem. Se aparecer uma verificação,
  ela é mostrada para você concluir.
