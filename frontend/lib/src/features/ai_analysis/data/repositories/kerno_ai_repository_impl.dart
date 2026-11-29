import '../../domain/entities/kerno_ai_diagnostic.dart';
import '../../domain/repositories/kerno_ai_repository.dart';
import '../datasources/kerno_ai_remote_data_source.dart';

class KernoAiRepositoryImpl implements KernoAiRepository {
  const KernoAiRepositoryImpl({required this.remoteDataSource});

  final KernoAiRemoteDataSource remoteDataSource;

  @override
  Future<KernoAiDiagnostic?> getCachedDiagnostic() {
    return remoteDataSource.fetchCachedDiagnostic();
  }

  @override
  Future<KernoAiDiagnostic> generateDiagnostic() {
    return remoteDataSource.generateDiagnostic();
  }

  @override
  Future<void> submitFeedback({
    required int diagnosticId,
    required KernoAiFeedbackRating rating,
  }) {
    return remoteDataSource.submitFeedback(
      diagnosticId: diagnosticId,
      rating: rating,
    );
  }
}
