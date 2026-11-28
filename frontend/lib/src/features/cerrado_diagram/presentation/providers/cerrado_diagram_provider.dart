import 'package:flutter/foundation.dart';

import '../../domain/entities/cerrado_asset_grade.dart';
import '../../domain/entities/cerrado_macro_class.dart';
import '../../domain/entities/cerrado_preferences.dart';
import '../../domain/entities/cerrado_template.dart';
import '../../domain/repositories/cerrado_diagram_repository.dart';
import '../../domain/services/cerrado_target_validator.dart';

enum CerradoDiagramStatus { initial, loading, loaded, error }

class CerradoDiagramProvider extends ChangeNotifier {
  CerradoDiagramProvider({required this.repository});

  final CerradoDiagramRepository repository;

  CerradoDiagramStatus _status = CerradoDiagramStatus.initial;
  CerradoTemplatesCatalog? _catalog;
  CerradoPreferences? _savedPreferences;
  String? _selectedTemplateCode;
  Map<CerradoMacroClass, String> _rawInputs = _emptyRawInputs();
  Map<CerradoMacroClass, int?> _parsedBps = _zeroParsedBps();
  bool _isSaving = false;
  bool _disposed = false;
  String? _errorMessage;
  String? _saveErrorMessage;
  String? _saveSuccessMessage;
  CerradoGradesSnapshot? _gradesSnapshot;
  List<CerradoAssetGradeItem> _gradeItems = const <CerradoAssetGradeItem>[];
  Map<String, int> _savedGradesByTicker = const <String, int>{};
  bool _isSavingGrades = false;
  bool _gradesReadOnlyUpgradeRequired = false;
  String? _gradesErrorMessage;
  String? _gradesSaveErrorMessage;
  String? _gradesSaveSuccessMessage;
  int _loadGeneration = 0;
  int _gradesGeneration = 0;
  int _inputSyncVersion = 0;

  CerradoDiagramStatus get status => _status;
  CerradoTemplatesCatalog? get catalog => _catalog;
  CerradoPreferences? get savedPreferences => _savedPreferences;
  String? get selectedTemplateCode => _selectedTemplateCode;
  Map<CerradoMacroClass, String> get rawInputs => Map.unmodifiable(_rawInputs);
  Map<CerradoMacroClass, int?> get parsedBps => Map.unmodifiable(_parsedBps);
  bool get isSaving => _isSaving;
  String? get errorMessage => _errorMessage;
  String? get saveErrorMessage => _saveErrorMessage;
  String? get saveSuccessMessage => _saveSuccessMessage;
  int get inputSyncVersion => _inputSyncVersion;
  CerradoGradesSnapshot? get gradesSnapshot => _gradesSnapshot;
  List<CerradoAssetGradeItem> get gradeItems => List.unmodifiable(_gradeItems);
  bool get isSavingGrades => _isSavingGrades;
  bool get gradesReadOnlyUpgradeRequired => _gradesReadOnlyUpgradeRequired;
  String? get gradesErrorMessage => _gradesErrorMessage;
  String? get gradesSaveErrorMessage => _gradesSaveErrorMessage;
  String? get gradesSaveSuccessMessage => _gradesSaveSuccessMessage;
  bool get hasPreferencesForGrades =>
      _gradesSnapshot?.hasPreferences ?? (_savedPreferences != null);
  bool get hasUnsavedGradeChanges => _gradeItems.any(
    (item) => _savedGradesByTicker[item.ticker] != item.qualityGrade,
  );
  Set<String> get dirtyGradeTickers => _gradeItems
      .where((item) => _savedGradesByTicker[item.ticker] != item.qualityGrade)
      .map((item) => item.ticker)
      .toSet();
  bool get canSaveGrades =>
      _status == CerradoDiagramStatus.loaded &&
      !_isSavingGrades &&
      !_gradesReadOnlyUpgradeRequired &&
      _gradeItems.isNotEmpty;

  CerradoTargetValidationResult get validation =>
      CerradoTargetValidator.validateAll(_parsedBps);

  bool get canSave =>
      _status == CerradoDiagramStatus.loaded &&
      !_isSaving &&
      validation.isValid;

  static Map<CerradoMacroClass, String> _emptyRawInputs() {
    return <CerradoMacroClass, String>{
      for (final macroClass in CerradoMacroClass.values) macroClass: '0,00',
    };
  }

  static Map<CerradoMacroClass, int?> _zeroParsedBps() {
    return <CerradoMacroClass, int?>{
      for (final macroClass in CerradoMacroClass.values) macroClass: 0,
    };
  }

  Future<void> load({bool silent = false}) async {
    final requestGeneration = ++_loadGeneration;
    _gradesGeneration++;
    if (!silent) {
      _status = CerradoDiagramStatus.loading;
      _errorMessage = null;
      _safeNotify();
    }

    try {
      String? gradesLoadError;
      final results = await Future.wait<Object?>(<Future<Object?>>[
        repository.getTemplates(),
        repository.getPreferences(),
        repository
            .getGrades()
            .then<CerradoGradesSnapshot?>((snapshot) => snapshot)
            .catchError((Object e, StackTrace stackTrace) {
              debugPrint(
                '[CerradoDiagramProvider] ERROR on load getGrades: $e\n$stackTrace',
              );
              gradesLoadError = _formatExceptionMessage(e);
              return null;
            }),
      ]);

      if (_disposed || requestGeneration != _loadGeneration) {
        return;
      }

      final catalog = results[0]! as CerradoTemplatesCatalog;
      final preferences = results[1] as CerradoPreferences?;
      final gradesSnapshot = results[2] as CerradoGradesSnapshot?;

      _catalog = catalog;
      _savedPreferences = preferences;
      _selectedTemplateCode = null;
      _saveErrorMessage = null;
      _saveSuccessMessage = null;
      _errorMessage = null;

      if (preferences != null) {
        _applyTargetsBps(preferences.targetsBps);
      } else {
        _rawInputs = _emptyRawInputs();
        _parsedBps = _zeroParsedBps();
        _inputSyncVersion++;
      }

      if (gradesSnapshot != null) {
        _applyGradesSnapshot(gradesSnapshot);
        _gradesErrorMessage = null;
      } else {
        _gradesErrorMessage = gradesLoadError;
      }

      _status = CerradoDiagramStatus.loaded;
      _safeNotify();
    } catch (e, stackTrace) {
      if (_disposed || requestGeneration != _loadGeneration) {
        return;
      }
      debugPrint('[CerradoDiagramProvider] ERROR on load: $e\n$stackTrace');
      _errorMessage = _formatExceptionMessage(e);
      if (!silent) {
        _status = CerradoDiagramStatus.error;
      }
      _safeNotify();
    }
  }

  void selectTemplate(CerradoTemplate template) {
    _selectedTemplateCode = template.code;
    _saveErrorMessage = null;
    _saveSuccessMessage = null;
    _applyTargetsBps(template.targetsBps);
    _safeNotify();
  }

  void updateTargetInput(CerradoMacroClass macroClass, String value) {
    _selectedTemplateCode = null;
    _saveErrorMessage = null;
    _saveSuccessMessage = null;
    _rawInputs = Map<CerradoMacroClass, String>.from(_rawInputs)
      ..[macroClass] = value;
    _parsedBps = Map<CerradoMacroClass, int?>.from(_parsedBps)
      ..[macroClass] = CerradoTargetValidator.parsePercentageToBps(value);
    _safeNotify();
  }

  Future<bool> savePreferences() async {
    if (!canSave) {
      return false;
    }

    final requestGeneration = _loadGeneration;
    _isSaving = true;
    _saveErrorMessage = null;
    _saveSuccessMessage = null;
    _safeNotify();

    try {
      final targetsToSave = <CerradoMacroClass, int>{
        for (final macroClass in CerradoMacroClass.values)
          macroClass: _parsedBps[macroClass] ?? 0,
      };

      final saved = await repository.savePreferences(
        targetsBps: targetsToSave,
        grahamMultiplier: _savedPreferences?.grahamMultiplier,
        grahamFilterEnabled: _savedPreferences?.grahamFilterEnabled,
      );

      if (_disposed || requestGeneration != _loadGeneration) {
        return false;
      }

      _savedPreferences = saved;
      _applyTargetsBps(saved.targetsBps);
      _isSaving = false;
      _saveSuccessMessage = 'Metas do Diagrama do Cerrado salvas com sucesso.';
      _safeNotify();
      if (!hasUnsavedGradeChanges) {
        final gradesGen = _gradesGeneration;
        await _reloadGradesOnly(requestGeneration, gradesGen);
      }
      return true;
    } catch (e, stackTrace) {
      if (_disposed || requestGeneration != _loadGeneration) {
        return false;
      }
      debugPrint(
        '[CerradoDiagramProvider] ERROR on savePreferences: $e\n$stackTrace',
      );
      _isSaving = false;
      _saveErrorMessage = _formatExceptionMessage(e);
      _safeNotify();
      return false;
    }
  }

  void updateAssetGrade(String ticker, int newGrade) {
    final clamped = newGrade.clamp(1, 10);
    final index = _gradeItems.indexWhere((item) => item.ticker == ticker);
    if (index < 0) {
      return;
    }

    final current = _gradeItems[index];
    final quarantined = clamped <= 4 || current.quarantineCorporateEvent;
    final double? nextCeiling;
    if (current.ceilingExempt) {
      nextCeiling = null;
    } else if (quarantined) {
      nextCeiling = 0.0;
    } else if (clamped >= 8) {
      nextCeiling = 10.0;
    } else {
      nextCeiling = 6.0;
    }

    final updated = List<CerradoAssetGradeItem>.from(_gradeItems);
    updated[index] = current.copyWith(
      qualityGrade: clamped,
      riskCeilingPct: nextCeiling,
      clearRiskCeilingPct: current.ceilingExempt,
      quarantined: quarantined,
    );

    _gradeItems = updated;
    _gradesSaveErrorMessage = null;
    _gradesSaveSuccessMessage = null;
    _safeNotify();
  }

  Future<bool> saveGrades() async {
    if (!canSaveGrades) {
      return false;
    }

    final requestGeneration = _loadGeneration;
    final gradesGeneration = ++_gradesGeneration;
    _isSavingGrades = true;
    _gradesSaveErrorMessage = null;
    _gradesSaveSuccessMessage = null;
    _safeNotify();

    try {
      final savedSnapshot = await repository.saveGrades(_gradeItems);
      if (_disposed ||
          requestGeneration != _loadGeneration ||
          gradesGeneration != _gradesGeneration) {
        return false;
      }

      _applyGradesSnapshot(savedSnapshot);
      _isSavingGrades = false;
      _gradesErrorMessage = null;
      _gradesSaveSuccessMessage = 'Notas de qualidade salvas com sucesso.';
      _safeNotify();
      return true;
    } on CerradoUpgradeRequiredException catch (e) {
      if (_disposed || requestGeneration != _loadGeneration) {
        return false;
      }
      _isSavingGrades = false;
      _gradesReadOnlyUpgradeRequired = true;
      _gradesSaveErrorMessage = e.message;
      _safeNotify();
      return false;
    } catch (e, stackTrace) {
      if (_disposed || requestGeneration != _loadGeneration) {
        return false;
      }
      debugPrint(
        '[CerradoDiagramProvider] ERROR on saveGrades: $e\n$stackTrace',
      );
      _isSavingGrades = false;
      _gradesSaveErrorMessage = _formatExceptionMessage(e);
      _safeNotify();
      return false;
    }
  }

  void reset() {
    _loadGeneration++;
    _gradesGeneration++;
    final hadState =
        _status != CerradoDiagramStatus.initial ||
        _catalog != null ||
        _savedPreferences != null ||
        _selectedTemplateCode != null ||
        _isSaving ||
        _errorMessage != null ||
        _saveErrorMessage != null ||
        _saveSuccessMessage != null ||
        _gradesSnapshot != null ||
        _gradeItems.isNotEmpty ||
        _isSavingGrades ||
        _gradesReadOnlyUpgradeRequired ||
        _gradesErrorMessage != null ||
        _gradesSaveErrorMessage != null ||
        _gradesSaveSuccessMessage != null;

    _status = CerradoDiagramStatus.initial;
    _catalog = null;
    _savedPreferences = null;
    _selectedTemplateCode = null;
    _rawInputs = _emptyRawInputs();
    _parsedBps = _zeroParsedBps();
    _isSaving = false;
    _errorMessage = null;
    _saveErrorMessage = null;
    _saveSuccessMessage = null;
    _gradesSnapshot = null;
    _gradeItems = const <CerradoAssetGradeItem>[];
    _savedGradesByTicker = const <String, int>{};
    _isSavingGrades = false;
    _gradesReadOnlyUpgradeRequired = false;
    _gradesErrorMessage = null;
    _gradesSaveErrorMessage = null;
    _gradesSaveSuccessMessage = null;
    _inputSyncVersion++;

    if (hadState) {
      _safeNotify();
    }
  }

  @override
  void dispose() {
    _disposed = true;
    super.dispose();
  }

  void _safeNotify() {
    if (!_disposed) {
      notifyListeners();
    }
  }

  void _applyTargetsBps(Map<CerradoMacroClass, int> targetsBps) {
    _rawInputs = <CerradoMacroClass, String>{
      for (final macroClass in CerradoMacroClass.values)
        macroClass: CerradoTargetValidator.formatBpsPtBr(
          targetsBps[macroClass] ?? 0,
        ),
    };
    _parsedBps = <CerradoMacroClass, int?>{
      for (final macroClass in CerradoMacroClass.values)
        macroClass: targetsBps[macroClass] ?? 0,
    };
    _inputSyncVersion++;
  }

  void _applyGradesSnapshot(CerradoGradesSnapshot snapshot) {
    _gradesSnapshot = snapshot;
    _gradeItems = List<CerradoAssetGradeItem>.from(snapshot.items);
    _savedGradesByTicker = <String, int>{
      for (final item in snapshot.items) item.ticker: item.qualityGrade,
    };
  }

  Future<void> _reloadGradesOnly(
    int requestGeneration,
    int gradesGeneration,
  ) async {
    try {
      final snapshot = await repository.getGrades();
      if (_disposed ||
          requestGeneration != _loadGeneration ||
          gradesGeneration != _gradesGeneration ||
          hasUnsavedGradeChanges) {
        return;
      }
      _applyGradesSnapshot(snapshot);
      _gradesErrorMessage = null;
      _safeNotify();
    } catch (e, stackTrace) {
      debugPrint(
        '[CerradoDiagramProvider] WARN failed to refresh grades after preferences save: $e\n$stackTrace',
      );
    }
  }

  String _formatExceptionMessage(Object error) {
    final text = error.toString();
    const prefix = 'Exception: ';
    if (text.startsWith(prefix)) {
      return text.substring(prefix.length);
    }
    return text;
  }
}
