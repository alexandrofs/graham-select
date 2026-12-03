import 'package:flutter/material.dart';
import '../../../../core/theme/kerno_tokens.dart';
import '../../domain/entities/relevant_fact.dart';

class RelevantFactCard extends StatelessWidget {
  final RelevantFact fact;
  final VoidCallback? onOpenUrl;

  const RelevantFactCard({super.key, required this.fact, this.onOpenUrl});

  @override
  Widget build(BuildContext context) {
    final t = KernoThemeData.of(context);
    final formattedDate = _formatDate(fact.publicationDate);

    return Card(
      margin: const EdgeInsets.only(bottom: 12),
      child: Padding(
        padding: const EdgeInsets.all(16.0),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              mainAxisAlignment: MainAxisAlignment.spaceBetween,
              children: [
                Row(
                  children: [
                    Text(
                      fact.ticker,
                      style: TextStyle(
                        fontSize: 16,
                        fontWeight: FontWeight.bold,
                        color: t.textPrimary,
                      ),
                    ),
                    const SizedBox(width: 8),
                    Container(
                      padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 3),
                      decoration: BoxDecoration(
                        color: t.brandPrimary.withValues(alpha: 0.15),
                        borderRadius: BorderRadius.circular(6),
                        border: Border.all(color: t.brandPrimary.withValues(alpha: 0.3)),
                      ),
                      child: Text(
                        fact.category,
                        style: TextStyle(
                          color: t.brandPrimary,
                          fontSize: 10,
                          fontWeight: FontWeight.bold,
                        ),
                      ),
                    ),
                  ],
                ),
                Text(
                  formattedDate,
                  style: TextStyle(color: t.textMuted, fontSize: 12),
                ),
              ],
            ),
            const SizedBox(height: 8),
            Text(
              fact.title,
              style: TextStyle(
                fontSize: 15,
                fontWeight: FontWeight.w600,
                color: t.textPrimary,
              ),
            ),
            if (fact.summary != null && fact.summary!.isNotEmpty) ...[
              const SizedBox(height: 6),
              Text(
                fact.summary!,
                maxLines: 3,
                overflow: TextOverflow.ellipsis,
                style: TextStyle(color: t.textSecondary, fontSize: 13, height: 1.3),
              ),
            ],
            if (fact.sourceUrl != null && fact.sourceUrl!.isNotEmpty) ...[
              const SizedBox(height: 10),
              Align(
                alignment: Alignment.centerRight,
                child: TextButton.icon(
                  onPressed: onOpenUrl,
                  icon: const Icon(Icons.open_in_new_rounded, size: 14),
                  label: const Text('Ver documento oficial', style: TextStyle(fontSize: 12)),
                  style: TextButton.styleFrom(
                    foregroundColor: t.brandPrimary,
                    padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 4),
                  ),
                ),
              ),
            ],
          ],
        ),
      ),
    );
  }

  String _formatDate(DateTime date) {
    final d = date.day.toString().padLeft(2, '0');
    final m = date.month.toString().padLeft(2, '0');
    final y = date.year.toString();
    final h = date.hour.toString().padLeft(2, '0');
    final min = date.minute.toString().padLeft(2, '0');
    return '$d/$m/$y $h:$min';
  }
}
