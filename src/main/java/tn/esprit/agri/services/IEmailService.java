package tn.esprit.agri.services;

import tn.esprit.agri.entities.Insurance;
import tn.esprit.agri.entities.User;

public interface IEmailService {
    void sendExpirationNotification(Insurance insurance, User farmer);
}