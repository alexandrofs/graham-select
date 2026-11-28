import '../../domain/entities/cerrado_asset_grade.dart';
import '../../domain/entities/cerrado_macro_class.dart';
import '../../domain/entities/cerrado_preferences.dart';
import '../../domain/entities/cerrado_template.dart';
import '../../domain/services/cerrado_target_validator.dart';

class CerradoTemplateModel extends CerradoTemplate {
  const CerradoTemplateModel({
    required super.code,
    required super.name,
    required super.description,
    required super.targetAcoesBrBps,
    required super.targetFiisBps,
    required super.targetRendaFixaBps,
    required super.targetInternacionalBps,
    required super.targetCriptoBps,
  });

  factory CerradoTemplateModel.fromJson(Map<String, dynamic> json) {
    return CerradoTemplateModel(
      code: (json['code'] ?? '').toString(),
      name: (json['name'] ?? '').toString(),
      description: (json['description'] ?? '').toString(),
      targetAcoesBrBps: CerradoTargetValidator.parseApiValueToBps(
        json['targetAcoesBr'],
      ),
      targetFiisBps: CerradoTargetValidator.parseApiValueToBps(
        json['targetFiis'],
      ),
      targetRendaFixaBps: CerradoTargetValidator.parseApiValueToBps(
        json['targetRendaFixa'],
      ),
      targetInternacionalBps: CerradoTargetValidator.parseApiValueToBps(
        json['targetInternacional'],
      ),
      targetCriptoBps: CerradoTargetValidator.parseApiValueToBps(
        json['targetCripto'],
      ),
    );
  }
}

class CerradoTemplatesCatalogModel extends CerradoTemplatesCatalog {
  const CerradoTemplatesCatalogModel({
    required super.defaultNeutralGrade,
    required super.cvmDisclaimer,
    required super.templates,
  });

  factory CerradoTemplatesCatalogModel.fromJson(Map<String, dynamic> json) {
    final rawTemplates = json['templates'];
    if (rawTemplates is! List) {
      throw const FormatException(
        'Resposta inválida: lista de templates ausente.',
      );
    }

    final templates = rawTemplates
        .whereType<Map>()
        .map(
          (item) => CerradoTemplateModel.fromJson(
            Map<String, dynamic>.from(item),
          ),
        )
        .toList(growable: false);

    final rawGrade = json['defaultNeutralGrade'];
    final defaultNeutralGrade = rawGrade is int
        ? rawGrade
        : int.tryParse(rawGrade?.toString() ?? '') ?? 6;

    return CerradoTemplatesCatalogModel(
      defaultNeutralGrade: defaultNeutralGrade,
      cvmDisclaimer: (json['cvmDisclaimer'] ?? '').toString(),
      templates: templates,
    );
  }
}

class CerradoPreferencesModel extends CerradoPreferences {
  const CerradoPreferencesModel({
    required super.id,
    required super.userId,
    required super.targetAcoesBrBps,
    required super.targetFiisBps,
    required super.targetRendaFixaBps,
    required super.targetInternacionalBps,
    required super.targetCriptoBps,
    required super.grahamMultiplier,
    required super.grahamFilterEnabled,
    super.updatedAt,
  });

  factory CerradoPreferencesModel.fromJson(Map<String, dynamic> json) {
    final rawId = json['id'];
    final rawUserId = json['userId'];
    final rawMultiplier = json['grahamMultiplier'];
    final rawUpdatedAt = json['updatedAt']?.toString();

    final grahamMultiplier = rawMultiplier is num
        ? rawMultiplier.toDouble()
        : double.tryParse(rawMultiplier?.toString() ?? '') ?? 1.30;

    return CerradoPreferencesModel(
      id: rawId is int ? rawId : int.tryParse(rawId?.toString() ?? '') ?? 0,
      userId: rawUserId is int
          ? rawUserId
          : int.tryParse(rawUserId?.toString() ?? '') ?? 0,
      targetAcoesBrBps: CerradoTargetValidator.parseApiValueToBps(
        json['targetAcoesBr'],
      ),
      targetFiisBps: CerradoTargetValidator.parseApiValueToBps(
        json['targetFiis'],
      ),
      targetRendaFixaBps: CerradoTargetValidator.parseApiValueToBps(
        json['targetRendaFixa'],
      ),
      targetInternacionalBps: CerradoTargetValidator.parseApiValueToBps(
        json['targetInternacional'],
      ),
      targetCriptoBps: CerradoTargetValidator.parseApiValueToBps(
        json['targetCripto'],
      ),
      grahamMultiplier: grahamMultiplier,
      grahamFilterEnabled: json['grahamFilterEnabled'] as bool? ?? true,
      updatedAt:
          rawUpdatedAt != null && rawUpdatedAt.isNotEmpty
              ? DateTime.tryParse(rawUpdatedAt)
              : null,
    );
  }

  static Map<String, dynamic> toUpdatePayload({
    required Map<CerradoMacroClass, int> targetsBps,
    double? grahamMultiplier,
    bool? grahamFilterEnabled,
  }) {
    final payload = <String, dynamic>{
      for (final macroClass in CerradoMacroClass.values)
        macroClass.jsonKey: CerradoTargetValidator.bpsToJsonDouble(
          targetsBps[macroClass] ?? 0,
        ),
    };
    if (grahamMultiplier != null && grahamMultiplier.isFinite) {
      payload['grahamMultiplier'] = double.parse(
        grahamMultiplier.toStringAsFixed(2),
      );
    }
    if (grahamFilterEnabled != null) {
      payload['grahamFilterEnabled'] = grahamFilterEnabled;
    }
    return payload;
  }
}

class CerradoAssetGradeItemModel extends CerradoAssetGradeItem {
  const CerradoAssetGradeItemModel({
    required super.ticker,
    required super.macroClass,
    required super.subClass,
    required super.qualityGrade,
    required super.riskCeilingPct,
    required super.ceilingExempt,
    required super.ceilingApplied,
    required super.quarantined,
    required super.quarantineCorporateEvent,
    required super.grossTargetPct,
    required super.effectiveTargetPct,
    super.updatedAt,
  });

  factory CerradoAssetGradeItemModel.fromJson(Map<String, dynamic> json) {
    final rawGrade = json['qualityGrade'];
    final parsedGrade = rawGrade is int
        ? rawGrade
        : int.tryParse(rawGrade?.toString() ?? '') ?? 6;
    final rawUpdatedAt = json['updatedAt']?.toString();

    return CerradoAssetGradeItemModel(
      ticker: (json['ticker'] ?? '').toString(),
      macroClass: (json['macroClass'] ?? '').toString(),
      subClass: (json['subClass'] ?? '').toString(),
      qualityGrade: parsedGrade.clamp(1, 10),
      riskCeilingPct: _parseOptionalDouble(json['riskCeilingPct']),
      ceilingExempt: json['ceilingExempt'] as bool? ?? false,
      ceilingApplied: json['ceilingApplied'] as bool? ?? false,
      quarantined: json['quarantined'] as bool? ?? false,
      quarantineCorporateEvent:
          json['quarantineCorporateEvent'] as bool? ?? false,
      grossTargetPct: _parseOptionalDouble(json['grossTargetPct']),
      effectiveTargetPct: _parseOptionalDouble(json['effectiveTargetPct']),
      updatedAt:
          rawUpdatedAt != null && rawUpdatedAt.isNotEmpty
              ? DateTime.tryParse(rawUpdatedAt)
              : null,
    );
  }

  static Map<String, dynamic> toUpdateItemPayload(CerradoAssetGradeItem item) {
    return <String, dynamic>{
      'ticker': item.ticker,
      'macroClass': item.macroClass,
      'subClass': item.subClass,
      'qualityGrade': item.qualityGrade.clamp(1, 10),
      'quarantineCorporateEvent': item.quarantineCorporateEvent,
    };
  }

  static double? _parseOptionalDouble(Object? raw) {
    if (raw == null) {
      return null;
    }
    if (raw is num) {
      final value = raw.toDouble();
      return value.isFinite ? value : null;
    }
    final parsed = double.tryParse(raw.toString());
    return parsed != null && parsed.isFinite ? parsed : null;
  }
}

class CerradoGradesSnapshotModel extends CerradoGradesSnapshot {
  const CerradoGradesSnapshotModel({
    required super.hasPreferences,
    required super.defaultNeutralGrade,
    required super.items,
  });

  factory CerradoGradesSnapshotModel.fromJson(Map<String, dynamic> json) {
    final rawItems = json['items'];
    if (rawItems is! List) {
      throw const FormatException(
        'Resposta inválida: lista de notas de ativos ausente.',
      );
    }

    final items = rawItems
        .whereType<Map>()
        .map(
          (item) => CerradoAssetGradeItemModel.fromJson(
            Map<String, dynamic>.from(item),
          ),
        )
        .toList(growable: false);

    final rawDefault = json['defaultNeutralGrade'];
    final defaultNeutralGrade = rawDefault is int
        ? rawDefault
        : int.tryParse(rawDefault?.toString() ?? '') ?? 6;

    return CerradoGradesSnapshotModel(
      hasPreferences: json['hasPreferences'] as bool? ?? false,
      defaultNeutralGrade: defaultNeutralGrade,
      items: items,
    );
  }
}
