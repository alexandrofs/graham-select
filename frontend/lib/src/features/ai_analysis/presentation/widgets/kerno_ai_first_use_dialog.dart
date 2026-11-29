import 'package:flutter/material.dart';

import '../../../../core/theme/kerno_tokens.dart';

/// Aviso transparente de primeiro uso do Kerno AI (LGPD Art. 9º): informa que
/// apenas a estrutura percentual anonimizada é processada por IA corporativa
/// sob contrato de proteção e Zero Data Retention. Renderizado inline (não
/// modal) para não bloquear a navegação; a confirmação é persistida pelo
/// `KernoAiProvider` em `FlutterSecureStorage`.
class KernoAiFirstUseDialog extends StatelessWidget {
  const KernoAiFirstUseDialog({
    super.key,
    required this.onAcknowledge,
  });

  static const String title = 'Como o Kerno AI trata seus dados';

  final VoidCallback onAcknowledge;

  @override
  Widget build(BuildContext context) {
    final tokens = KernoThemeData.of(context);
    return Semantics(
      container: true,
      label: 'Aviso de privacidade do Kerno AI',
      child: Container(
        key: const Key('kerno_ai_first_use_notice'),
        padding: const EdgeInsets.all(KernoSpacing.s4),
        decoration: BoxDecoration(
          color: tokens.brandAccentSoft,
          borderRadius: BorderRadius.circular(KernoRadius.lg),
          border: Border.all(color: tokens.brandPrimary),
        ),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: <Widget>[
            Row(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: <Widget>[
                Icon(Icons.shield_outlined, color: tokens.brandPrimary),
                const SizedBox(width: KernoSpacing.s2),
                Expanded(
                  child: Semantics(
                    header: true,
                    child: Text(
                      title,
                      softWrap: true,
                      style: KernoTypography.heading3(color: tokens.textPrimary),
                    ),
                  ),
                ),
              ],
            ),
            const SizedBox(height: KernoSpacing.s3),
            Text(
              'Antes de gerar o diagnóstico, o Sanitizador LGPD do Kerno remove '
              'nomes, CPFs, e-mails, corretoras e todos os valores em R\$. '
              'Somente a estrutura percentual anonimizada da carteira (pesos em %, '
              'notas de qualidade e tickers públicos) é processada por IA '
              'corporativa (Google Gemini) sob contrato de proteção de dados e '
              'Zero Data Retention (Art. 9º da LGPD).',
              softWrap: true,
              style: KernoTypography.bodySm(color: tokens.textPrimary)
                  .copyWith(fontWeight: FontWeight.w400),
            ),
            const SizedBox(height: KernoSpacing.s2),
            Text(
              'Os valores em R\$ exibidos nos cartões são calculados localmente '
              'pelo Kerno e nunca são enviados ao modelo de linguagem.',
              softWrap: true,
              style: KernoTypography.caption(color: tokens.textSecondary),
            ),
            const SizedBox(height: KernoSpacing.s4),
            ConstrainedBox(
              constraints: const BoxConstraints(
                minHeight: KernoSpacing.touchTargetMin,
              ),
              child: FilledButton.icon(
                key: const Key('kerno_ai_first_use_acknowledge'),
                onPressed: onAcknowledge,
                icon: const Icon(Icons.check),
                label: const Text('Entendi e quero continuar'),
              ),
            ),
          ],
        ),
      ),
    );
  }
}
