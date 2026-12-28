# NutriDespensa

App Android que ajuda a cumprir um plano alimentar com os produtos que a pessoa tem em casa ou pensa comprar. Lê rótulos e códigos de barras, monta dietas, mostra o que falta ou excede as metas e sugere ajustes.

Projeto académico de Computação Móvel, para adultos saudáveis em Portugal. **Dá informação geral e não substitui aconselhamento clínico.**

## O que faz

1. **Perfil e metas:** calcula as metas diárias a partir do perfil e do objetivo (perder peso, manter ou ganhar massa muscular). As metas podem ser mudadas à mão.
2. **Adicionar produtos:** por foto do rótulo, código de barras, alimento da tabela INSA ou à mão. Os valores são sempre confirmados antes de guardar.
3. **Despensa:** guarda o que há em casa, com quantidades.
4. **Dietas:** montam-se com produtos da despensa, produtos por comprar e alimentos genéricos.
5. **Análise:** compara o total da dieta com as metas.
6. **Sugestões:** propõe adicionar, remover ou substituir alimentos e mostra o antes e o depois.
7. **Lista de compras:** junta o que falta comprar e passa para a despensa o que já foi comprado.

## Arquitetura

```mermaid
flowchart TD
    U([Utilizador]) --> UI

    subgraph APP["App Android (Kotlin)"]
        UI["Ecrãs<br/>Jetpack Compose"]
        CAM["Câmara<br/>CameraX"]
        VM["AppViewModel<br/>estado da app"]
        DOM["Regras (domain)<br/>metas, análise, sugestões"]
        OCR["Leitura no telemóvel<br/>ML Kit"]
        PAR["LabelParser<br/>extrair e validar valores"]
        REPO["Repository"]
        CACHE[("Cache local<br/>do Firestore")]
        INSA[("Tabela INSA<br/>ficheiro JSON na app")]
    end

    subgraph NET["Serviços na internet"]
        AUTH["Firebase Authentication"]
        FS[("Cloud Firestore")]
        OFF["Open Food Facts"]
    end

    UI -- "entrar e criar conta" --> AUTH
    UI --> CAM --> OCR
    OCR -- "texto do rótulo" --> PAR
    PAR -- "valores para confirmar" --> UI
    OCR -- "código de barras" --> OFF
    OFF -- "valores para confirmar" --> UI
    UI <--> VM
    VM --> DOM
    INSA --> VM
    VM <--> REPO
    REPO <--> CACHE
    CACHE <-- "sincroniza quando há rede" --> FS
```

| Pasta | O que tem |
| --- | --- |
| [`ui/`](app/src/main/java/pt/umaia/nutridespensa/ui) | Navegação, estado da app, componentes comuns e ecrãs |
| [`domain/`](app/src/main/java/pt/umaia/nutridespensa/domain) | Regras e contas, sem ecrãs, para se poderem testar à parte |
| [`data/`](app/src/main/java/pt/umaia/nutridespensa/data) | Modelos, Firestore, ML Kit, tabela INSA e Open Food Facts |

### Dados no Firestore

```text
users/{uid}                 perfil, objetivo, metas e dieta ativa
users/{uid}/products/{id}   produtos da despensa e por comprar
users/{uid}/diets/{id}      dietas com as suas refeições
users/{uid}/shopping/{id}   itens escritos à mão na lista de compras
```

As [regras de segurança](firestore.rules) só deixam cada pessoa ler e escrever os seus próprios dados.

## Como funciona

### Leitura do rótulo

1. O ML Kit lê o texto da foto **no telemóvel**, sem precisar de rede e sem enviar a imagem.
2. O [`LabelParser`](app/src/main/java/pt/umaia/nutridespensa/domain/LabelParser.kt) procura o nome de cada nutriente e o número que está na mesma linha. Se a tabela vier partida em blocos, usa a posição do texto na imagem para encontrar a primeira coluna, normalmente a de 100 g.
3. Se o rótulo só tiver valores por porção, a app pede para os converter.

### Dicas para uma boa leitura

- **Rótulo:** a foto tem de estar boa e focada, com a tabela nutricional inteira e bem iluminada. Assim, a app consegue ler tudo ou quase tudo. O que faltar completa-se à mão.
- **Código de barras:** basta apontar a câmara. Praticamente sempre lê de imediato, sem ser preciso escrever o código.

### Validação dos valores

Um campo fica assinalado quando não foi lido ou quando é suspeito:

- mais de 100 g de um nutriente em 100 g de produto;
- saturados acima da gordura, ou açúcares acima dos carboidratos;
- soma dos nutrientes acima de 100 g;
- energia que não bate certo com a gordura, os carboidratos, a proteína e a fibra.

A pessoa confirma ou corrige estes campos antes de guardar. Se a leitura falhar, pode repetir a foto ou escrever tudo à mão.

### Metas

- **Energia:** equação de Mifflin-St Jeor × nível de atividade, com −15 % para perder peso e +10 % para ganhar massa.
- **Proteína:** 1,4 g por kg de peso para manter e 1,8 g por kg para perder ou ganhar.
- **Gordura:** 30 % da energia. Os carboidratos ficam com o resto.
- **Fibra e sal:** pelo menos 25 g de fibra e no máximo 5 g de sal.

### Sugestões

São feitas por regras, no telemóvel, **sem inteligência artificial**:

1. **Alimento que não há em casa:** troca-o pelo mais parecido nos nutrientes, primeiro da despensa e depois da tabela INSA.
2. **Nutriente em falta:** escolhe um alimento rico nesse nutriente, numa quantidade que não passa de uma porção normal.
3. **Nutriente a mais:** troca o alimento que mais contribui por outro com pelo menos 30 % menos. Se não houver, propõe removê-lo.
4. **Energia a mais:** troca por alimentos menos calóricos com o mesmo papel no prato.

As sugestões das regras 2 a 4 não criam um excesso novo.

### Sem rede

A sessão iniciada, a despensa, as dietas e a leitura de rótulos continuam disponíveis. As alterações ficam guardadas no telemóvel e são enviadas quando a ligação volta. Entrar, criar conta e procurar códigos de barras precisam de internet.

## Tecnologias

Kotlin, Jetpack Compose (Material 3), CameraX, ML Kit (Text Recognition e Barcode Scanning), Firebase Authentication e Cloud Firestore. Funciona a partir do Android 8.0 (API 26).

## Instalar e correr

1. Abre a pasta do projeto no Android Studio, com JDK 21.
2. Cria um projeto no Firebase com uma app Android de nome `pt.umaia.nutridespensa` e a chave SHA-1 do teu computador.
3. No Firebase, ativa o Firestore e os inícios de sessão por e-mail e por Google.
4. Descarrega o `google-services.json` e põe-no na pasta `app/`. Este ficheiro não está no repositório.
5. Publica as regras: `firebase deploy --only firestore:rules`
6. Corre a app num telemóvel ou emulador.

## Testes

Testes das regras (metas, leitura de rótulos, validação, análise e sugestões):

```powershell
.\gradlew :app:testDebugUnitTest
```

Os testes de ecrã estão em [`app/src/androidTest`](app/src/androidTest/java/pt/umaia/nutridespensa) e precisam de um emulador ou telemóvel de teste. Este comando pode desinstalar a app desse aparelho no fim:

```powershell
.\gradlew :app:connectedDebugAndroidTest
```

## Limitações

- A leitura pode falhar com reflexos, pouca luz, fotos desfocadas ou embalagens curvas. Por isso, a confirmação é obrigatória.
- A tabela de alimentos genéricos tem 46 alimentos, uma pequena parte da tabela do INSA.
- O Open Food Facts é preenchido por voluntários: há produtos em falta ou com valores errados.
- As sugestões olham para os nutrientes. Não conhecem gostos, alergias nem preços.
- Fora do âmbito: aconselhamento clínico, dietas para doenças, grávidas ou menores, reconhecimento de refeições por foto, relógios inteligentes, painel para nutricionistas, pagamentos e outros países.

## Próximos passos

- Juntar mais alimentos da tabela do INSA.
- Experimentar um modelo premium com sugestões e comparações avançadas.

## Fontes dos dados

- **Alimentos genéricos:** Tabela da Composição de Alimentos. Instituto Nacional de Saúde Doutor Ricardo Jorge, I. P. - INSA. v 7.1 - 2026 ([portfir.insa.min-saude.pt](https://portfir.insa.min-saude.pt)).
- **Códigos de barras:** [Open Food Facts](https://world.openfoodfacts.org), sob a licença Open Database License (ODbL).
- **Rótulos:** valores lidos e confirmados por cada pessoa.
