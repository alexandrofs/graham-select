import '../../domain/entities/gps_simulation.dart';
import '../../domain/repositories/gps_repository.dart';
import '../datasources/gps_remote_data_source.dart';

class GpsRepositoryImpl implements GpsRepository {
  const GpsRepositoryImpl({required this.remoteDataSource});

  final GpsRemoteDataSource remoteDataSource;

  @override
  Future<GpsSimulation> simulate(double amount) =>
      remoteDataSource.simulate(amount);
}
